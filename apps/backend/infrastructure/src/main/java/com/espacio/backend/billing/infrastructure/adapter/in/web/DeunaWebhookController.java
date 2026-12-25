package com.espacio.backend.billing.infrastructure.adapter.in.web;

import com.espacio.backend.billing.application.port.in.HandlePaymentWebhookUseCase;
import com.espacio.backend.billing.domain.EscrowAccount;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Webhook receiver for Deuna Empresas (Banco Pichincha) payment confirmations.
 * Validated via HMAC-SHA256 signature header when live credentials are configured.
 */
@RestController
@RequestMapping("/api/v1/webhooks")
public class DeunaWebhookController {

    private final HandlePaymentWebhookUseCase handlePaymentWebhookUseCase;
    private final ObjectMapper objectMapper;

    public DeunaWebhookController(
            HandlePaymentWebhookUseCase handlePaymentWebhookUseCase,
            ObjectMapper objectMapper
    ) {
        this.handlePaymentWebhookUseCase = handlePaymentWebhookUseCase;
        this.objectMapper = objectMapper;
    }

    @PostMapping("/deuna")
    public ResponseEntity<WebhookAck> handleDeunaWebhook(
            @RequestBody String rawPayload,
            @RequestHeader(value = "X-Deuna-Signature", required = false) String signatureHeader
    ) throws Exception {
        JsonNode root = objectMapper.readTree(rawPayload);
        String reference = textOf(root, "transactionId", "paymentReference", "reference");
        String status = textOf(root, "status", "event", "state");
        if (reference == null || reference.isBlank()) {
            return ResponseEntity.badRequest().body(new WebhookAck("IGNORED", null, "Missing transactionId/paymentReference"));
        }
        EscrowAccount updated = handlePaymentWebhookUseCase.handleWebhook(
                new HandlePaymentWebhookUseCase.PaymentWebhookEvent(
                        "DEUNA",
                        reference,
                        status == null ? "SUCCEEDED" : status,
                        rawPayload,
                        signatureHeader
                )
        );
        return ResponseEntity.ok(new WebhookAck(updated.status().name(), updated.paymentReference(), "PROCESSED"));
    }

    private static String textOf(JsonNode node, String... fieldNames) {
        if (node == null) {
            return null;
        }
        for (String name : fieldNames) {
            JsonNode child = node.get(name);
            if (child != null && !child.isNull() && !child.asText().isBlank()) {
                return child.asText();
            }
        }
        return null;
    }

    public record WebhookAck(String escrowStatus, String paymentReference, String outcome) {}
}
