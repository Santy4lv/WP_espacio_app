package com.espacio.backend.billing.application.port.out;

import com.espacio.backend.billing.domain.EscrowAccount;
import java.util.Optional;
import java.util.UUID;

public interface EscrowRepositoryPort {

    Optional<EscrowAccount> findById(UUID escrowAccountId);

    Optional<EscrowAccount> findByVisitId(UUID visitId);

    Optional<EscrowAccount> findByPaymentReference(String paymentReference);

    Optional<EscrowAccount> findByIdempotencyKey(String idempotencyKey);

    EscrowAccount save(EscrowAccount escrowAccount);
}
