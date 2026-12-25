package com.espacio.backend.billing.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record WalletTransaction(
        UUID transactionId,
        String tenantId,
        TransactionType type,
        long amountCents,
        long feeCents,
        String referenceId,
        String description,
        Instant createdAt
) {
    public enum TransactionType {
        TOP_UP_DEUNA,
        ESCROW_LOCK,
        ESCROW_RETURN,
        BANK_REFUND
    }

    public WalletTransaction {
        Objects.requireNonNull(transactionId, "transactionId is required");
        Objects.requireNonNull(tenantId, "tenantId is required");
        Objects.requireNonNull(type, "type is required");
        createdAt = createdAt == null ? Instant.now() : createdAt;
    }
}
