package com.espacio.backend.billing.application.port.in;

import com.espacio.backend.billing.domain.EscrowAccount;
import java.util.Optional;
import java.util.UUID;

public interface GetEscrowStatusUseCase {

    EscrowAccount getEscrow(UUID escrowAccountId);

    Optional<EscrowAccount> findByVisitId(UUID visitId);
}
