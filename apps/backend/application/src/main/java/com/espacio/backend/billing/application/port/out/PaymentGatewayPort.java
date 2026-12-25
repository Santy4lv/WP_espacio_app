package com.espacio.backend.billing.application.port.out;

import com.espacio.backend.billing.domain.PaymentMethodType;
import java.time.Instant;
import java.util.UUID;

/**
 * Provider-agnostic outbound payment port.
 * Currently backed by SimulatedDeunaGatewayAdapter or DeunaMerchantApiAdapter;
 * replaceable with PayPhone, Kushki, or Stripe without changing domain/application rules.
 */
public interface PaymentGatewayPort {

    record PaymentRequestCommand(
            UUID escrowAccountId,
            UUID visitId,
            String tenantId,
            long totalChargeCents,
            String currency,
            PaymentMethodType paymentMethod,
            String description,
            String idempotencyKey
    ) {}

    record PaymentRequestResult(
            String provider,
            String paymentReference,
            String qrPayload,
            String paymentLink,
            String uniqueCode,
            Instant codeExpiresAt,
            String mode
    ) {}

    String providerName();

    boolean isSimulated();

    int processingFeeBps();

    PaymentRequestResult createPaymentRequest(PaymentRequestCommand command);

    boolean verifyWebhookSignature(String rawPayload, String signatureHeader);
}
