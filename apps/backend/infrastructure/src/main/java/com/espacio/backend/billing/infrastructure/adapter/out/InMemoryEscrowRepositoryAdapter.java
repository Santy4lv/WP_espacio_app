package com.espacio.backend.billing.infrastructure.adapter.out;

import com.espacio.backend.billing.application.port.out.EscrowRepositoryPort;
import com.espacio.backend.billing.domain.EscrowAccount;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Repository;

@Repository
public class InMemoryEscrowRepositoryAdapter implements EscrowRepositoryPort {

    private final Map<UUID, EscrowAccount> byId = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> idByVisitId = new ConcurrentHashMap<>();
    private final Map<String, UUID> idByReference = new ConcurrentHashMap<>();
    private final Map<String, UUID> idByIdempotency = new ConcurrentHashMap<>();

    @Override
    public Optional<EscrowAccount> findById(UUID escrowAccountId) {
        return Optional.ofNullable(byId.get(escrowAccountId));
    }

    @Override
    public Optional<EscrowAccount> findByVisitId(UUID visitId) {
        UUID id = idByVisitId.get(visitId);
        return id == null ? Optional.empty() : Optional.ofNullable(byId.get(id));
    }

    @Override
    public Optional<EscrowAccount> findByPaymentReference(String paymentReference) {
        if (paymentReference == null) {
            return Optional.empty();
        }
        UUID id = idByReference.get(paymentReference);
        return id == null ? Optional.empty() : Optional.ofNullable(byId.get(id));
    }

    @Override
    public Optional<EscrowAccount> findByIdempotencyKey(String idempotencyKey) {
        if (idempotencyKey == null) {
            return Optional.empty();
        }
        UUID id = idByIdempotency.get(idempotencyKey);
        return id == null ? Optional.empty() : Optional.ofNullable(byId.get(id));
    }

    @Override
    public EscrowAccount save(EscrowAccount escrowAccount) {
        byId.put(escrowAccount.escrowAccountId(), escrowAccount);
        idByVisitId.put(escrowAccount.visitId(), escrowAccount.escrowAccountId());
        idByReference.put(escrowAccount.paymentReference(), escrowAccount.escrowAccountId());
        idByIdempotency.put(escrowAccount.idempotencyKey(), escrowAccount.escrowAccountId());
        return escrowAccount;
    }
}
