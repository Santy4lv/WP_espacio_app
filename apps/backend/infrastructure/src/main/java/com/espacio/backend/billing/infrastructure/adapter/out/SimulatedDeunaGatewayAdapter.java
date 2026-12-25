package com.espacio.backend.billing.infrastructure.adapter.out;

import com.espacio.backend.billing.application.port.out.PaymentGatewayPort;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Locale;

/**
 * Local sandbox adapter modeling Deuna Empresas (Banco Pichincha) API behavior:
 * dynamic QR payload, mobile payment link, and 6-digit unique code (3-minute TTL).
 */
public class SimulatedDeunaGatewayAdapter implements PaymentGatewayPort {

    private static final SecureRandom RANDOM = new SecureRandom();
    private final int feeBps;

    public SimulatedDeunaGatewayAdapter(int feeBps) {
        this.feeBps = feeBps > 0 ? feeBps : 200;
    }

    @Override
    public String providerName() {
        return "DEUNA";
    }

    @Override
    public boolean isSimulated() {
        return true;
    }

    @Override
    public int processingFeeBps() {
        return feeBps;
    }

    @Override
    public PaymentRequestResult createPaymentRequest(PaymentRequestCommand command) {
        String shortId = command.escrowAccountId().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
        String reference = "deuna_sim_" + shortId.toLowerCase(Locale.ROOT);
        String formattedTotal = String.format(Locale.US, "%.2f", command.totalChargeCents() / 100.0);
        String uniqueCode = String.format(Locale.US, "%06d", RANDOM.nextInt(1_000_000));
        Instant codeExpiresAt = Instant.now().plusSeconds(180); // Deuna 3-minute TTL

        String qrPayload = "DEUNA|SIM|ESPACIO|" + reference + "|USD|" + formattedTotal + "|CODE=" + uniqueCode;
        String paymentLink = "https://deuna-sandbox.espacio.local/pay/" + reference + "?amount=" + formattedTotal;

        return new PaymentRequestResult(
                providerName(),
                reference,
                qrPayload,
                paymentLink,
                uniqueCode,
                codeExpiresAt,
                "simulated"
        );
    }

    @Override
    public boolean verifyWebhookSignature(String rawPayload, String signatureHeader) {
        // Sandbox accepts local webhook invocations for E2E testing.
        return true;
    }
}
