package com.espacio.backend.billing.application.port.in;

import com.espacio.backend.billing.domain.EscrowAccount;

public interface HandlePaymentWebhookUseCase {

    record PaymentWebhookEvent(
            String provider,
            String paymentReference,
            String status,
            String rawPayload,
            String signatureHeader
    ) {}

    EscrowAccount handleWebhook(PaymentWebhookEvent event);
}
