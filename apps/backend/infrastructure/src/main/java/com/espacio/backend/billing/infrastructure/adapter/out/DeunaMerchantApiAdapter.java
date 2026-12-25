package com.espacio.backend.billing.infrastructure.adapter.out;

import com.espacio.backend.billing.application.port.out.PaymentGatewayPort;
import com.espacio.backend.billing.infrastructure.config.BillingProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/**
 * Production-ready HTTP adapter scaffold for Deuna Empresas (Banco Pichincha) API.
 * Activates automatically when DEUNA_API_BASE_URL and DEUNA_API_KEY are provided.
 */
public class DeunaMerchantApiAdapter implements PaymentGatewayPort {

    private final BillingProperties.Deuna config;
    private final int feeBps;
    private final RestClient restClient;

    public DeunaMerchantApiAdapter(BillingProperties.Deuna config, int feeBps) {
        this.config = config;
        this.feeBps = feeBps > 0 ? feeBps : 200;
        this.restClient = RestClient.builder()
                .baseUrl(config.apiBaseUrl())
                .defaultHeader("x-api-key", config.apiKey())
                .defaultHeader("x-api-secret", config.apiSecret() == null ? "" : config.apiSecret())
                .build();
    }

    @Override
    public String providerName() {
        return "DEUNA";
    }

    @Override
    public boolean isSimulated() {
        return false;
    }

    @Override
    public int processingFeeBps() {
        return feeBps;
    }

    @Override
    @SuppressWarnings("unchecked")
    public PaymentRequestResult createPaymentRequest(PaymentRequestCommand command) {
        Map<String, Object> body = Map.of(
                "pointOfSale", config.pointOfSale() == null ? "ESPACIO-WEB" : config.pointOfSale(),
                "qrType", "dynamic",
                "amount", command.totalChargeCents() / 100.0,
                "currency", command.currency(),
                "detail", command.description(),
                "internalTransactionReference", command.escrowAccountId().toString(),
                "format", "2"
        );

        Map<String, Object> response = restClient.post()
                .uri("/merchant/v1/payment/request")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", command.idempotencyKey())
                .body(body)
                .retrieve()
                .body(Map.class);

        if (response == null) {
            throw new IllegalStateException("Deuna API returned an empty response");
        }
        String reference = String.valueOf(response.getOrDefault("transactionId", command.escrowAccountId().toString()));
        String qr = response.get("qr") == null ? null : String.valueOf(response.get("qr"));
        String deeplink = response.get("deeplink") == null ? null : String.valueOf(response.get("deeplink"));
        String numericCode = response.get("numericCode") == null ? null : String.valueOf(response.get("numericCode"));
        return new PaymentRequestResult(
                providerName(),
                reference,
                qr,
                deeplink,
                numericCode,
                Instant.now().plusSeconds(180),
                "live"
        );
    }

    @Override
    public boolean verifyWebhookSignature(String rawPayload, String signatureHeader) {
        String secret = config.webhookSecret();
        if (secret == null || secret.isBlank()) {
            return false;
        }
        if (signatureHeader == null || signatureHeader.isBlank() || rawPayload == null) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String expected = HexFormat.of().formatHex(mac.doFinal(rawPayload.getBytes(StandardCharsets.UTF_8)));
            return MessageDigest.isEqual(
                    expected.getBytes(StandardCharsets.UTF_8),
                    signatureHeader.trim().toLowerCase().getBytes(StandardCharsets.UTF_8)
            );
        } catch (Exception ex) {
            return false;
        }
    }
}
