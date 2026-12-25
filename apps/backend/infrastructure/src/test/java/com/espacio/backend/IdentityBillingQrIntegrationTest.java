package com.espacio.backend;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(properties = {
    "management.health.redis.enabled=false",
    "espacio.security.local-jwt.enabled=true",
    "espacio.scheduling.redis-lock-enabled=false"
})
@AutoConfigureMockMvc
class IdentityBillingQrIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void fullE2eFlowRegisterVisitDeunaFeeQrCheckInAndZeroFeeWalletReuse() throws Exception {
        String uniqueUser = "e2e_" + System.nanoTime();
        if (uniqueUser.length() > 30) {
            uniqueUser = uniqueUser.substring(0, 30);
        }

        // 1. Register (username + password, NO email required)
        MvcResult registerResult = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","password":"Password123","role":"TENANT"}
                                """.formatted(uniqueUser)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.user.username").value(uniqueUser))
                .andExpect(jsonPath("$.user.role").value("TENANT"))
                .andReturn();

        JsonNode registerJson = objectMapper.readTree(registerResult.getResponse().getContentAsString());
        String token = registerJson.get("accessToken").asText();

        // Duplicate username rejected with 409 Conflict
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","password":"Password123","role":"TENANT"}
                                """.formatted(uniqueUser)))
                .andExpect(status().isConflict());

        // Login succeeds and /me resolves claims
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","password":"Password123"}
                                """.formatted(uniqueUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.username").value(uniqueUser));

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(uniqueUser));

        // 2. Schedule Visit 1 against seeded property
        Instant start1 = Instant.now().plus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.HOURS);
        Instant end1 = start1.plus(1, ChronoUnit.HOURS);
        MvcResult visit1Res = mockMvc.perform(post("/api/v1/visits")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "propertyId": "11111111-1111-4111-8111-111111111111",
                                  "visitorName": "E2E Visitor",
                                  "slotStartAt": "%s",
                                  "slotEndAt": "%s",
                                  "notes": "Testing Deuna + QR"
                                }
                                """.formatted(start1, end1)))
                .andExpect(status().isCreated())
                .andReturn();
        String visit1Id = objectMapper.readTree(visit1Res.getResponse().getContentAsString()).get("visitId").asText();

        // 3. Create Deuna Escrow Intent ($10.00 deposit + $0.20 fee = $10.20 total)
        MvcResult escrowRes = mockMvc.perform(post("/api/v1/billing/escrow/intent")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "visitId": "%s",
                                  "depositAmountCents": 1000,
                                  "currency": "USD",
                                  "paymentMethod": "DEUNA_QR"
                                }
                                """.formatted(visit1Id)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.provider").value("DEUNA"))
                .andExpect(jsonPath("$.mode").value("simulated"))
                .andExpect(jsonPath("$.depositAmountCents").value(1000))
                .andExpect(jsonPath("$.processingFeeCents").value(20))
                .andExpect(jsonPath("$.totalChargedCents").value(1020))
                .andExpect(jsonPath("$.uniqueCode").isString())
                .andReturn();
        JsonNode escrowJson = objectMapper.readTree(escrowRes.getResponse().getContentAsString());
        String paymentReference = escrowJson.get("paymentReference").asText();

        // 4. Confirm payment via Deuna webhook -> HELD + QR issued
        mockMvc.perform(post("/api/v1/webhooks/deuna")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"transactionId":"%s","status":"SUCCEEDED"}
                                """.formatted(paymentReference)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.escrowStatus").value("HELD"))
                .andExpect(jsonPath("$.outcome").value("PROCESSED"));

        // 5. Fetch QR Check-In pass
        MvcResult qrRes = mockMvc.perform(get("/api/v1/visits/{visitId}/qr-pass", visit1Id)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.visitCheckInToken", startsWith("ESPQR-")))
                .andReturn();
        String qrToken = objectMapper.readTree(qrRes.getResponse().getContentAsString()).get("visitCheckInToken").asText();

        // Reject invalid QR token
        mockMvc.perform(post("/api/v1/visits/{visitId}/check-in", visit1Id)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"ESPQR-WRONG\"}"))
                .andExpect(status().isUnprocessableEntity());

        // 6. Valid QR check-in -> CHECKED_IN + $10.00 returned to ESPACIO Wallet at $0.00 fee
        mockMvc.perform(post("/api/v1/visits/{visitId}/check-in", visit1Id)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"%s"}
                                """.formatted(qrToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.visit.status").value("CHECKED_IN"))
                .andExpect(jsonPath("$.walletReturnedCents").value(1000))
                .andExpect(jsonPath("$.walletBalanceCents").value(1000))
                .andExpect(jsonPath("$.escrowStatus").value("REFUNDED_TO_WALLET"));

        // 7. Schedule Visit 2 & reuse ESPACIO Wallet balance at $0.00 processing fee!
        Instant start2 = Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.HOURS);
        Instant end2 = start2.plus(1, ChronoUnit.HOURS);
        MvcResult visit2Res = mockMvc.perform(post("/api/v1/visits")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "propertyId": "22222222-2222-4222-8222-222222222222",
                                  "visitorName": "E2E Visitor",
                                  "slotStartAt": "%s",
                                  "slotEndAt": "%s",
                                  "notes": "Reusing ESPACIO Wallet"
                                }
                                """.formatted(start2, end2)))
                .andExpect(status().isCreated())
                .andReturn();
        String visit2Id = objectMapper.readTree(visit2Res.getResponse().getContentAsString()).get("visitId").asText();

        mockMvc.perform(post("/api/v1/billing/escrow/intent")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "visitId": "%s",
                                  "depositAmountCents": 1000,
                                  "currency": "USD",
                                  "paymentMethod": "ESPACIO_WALLET"
                                }
                                """.formatted(visit2Id)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.provider").value("ESPACIO_WALLET"))
                .andExpect(jsonPath("$.processingFeeCents").value(0))
                .andExpect(jsonPath("$.totalChargedCents").value(1000))
                .andExpect(jsonPath("$.status").value("HELD"));

        mockMvc.perform(get("/api/v1/billing/wallet")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balanceCents").value(0))
                .andExpect(jsonPath("$.transactions").isArray());
    }
}
