package com.espacio.backend.billing.application.port.in;

import com.espacio.backend.billing.domain.EscrowAccount;
import com.espacio.backend.billing.domain.PaymentMethodType;
import java.util.UUID;

public interface CreateEscrowIntentUseCase {

    record CreateEscrowCommand(
            UUID visitId,
            String tenantId,
            long depositAmountCents,
            String currency,
            PaymentMethodType paymentMethod,
            String idempotencyKey
    ) {}

    EscrowAccount createEscrowIntent(CreateEscrowCommand command);
}
