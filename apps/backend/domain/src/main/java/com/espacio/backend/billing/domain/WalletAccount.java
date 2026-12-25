package com.espacio.backend.billing.domain;

import com.espacio.backend.catalog.domain.DomainInvariantException;
import java.time.Instant;
import java.util.Objects;

/**
 * Internal reusable ESPACIO credit wallet used to hold returned attendance deposits at $0.00 fee.
 */
public final class WalletAccount {

    private final String tenantId;
    private long balanceCents;
    private final String currency;
    private Instant updatedAt;

    public WalletAccount(String tenantId, long balanceCents, String currency, Instant updatedAt) {
        if (tenantId == null || tenantId.isBlank()) {
            throw new DomainInvariantException("TENANT_ID_REQUIRED", "tenantId is required for wallet");
        }
        if (balanceCents < 0) {
            throw new DomainInvariantException("WALLET_BALANCE_NEGATIVE", "Wallet balance cannot be negative");
        }
        this.tenantId = tenantId;
        this.balanceCents = balanceCents;
        this.currency = (currency == null || currency.isBlank()) ? "USD" : currency.toUpperCase();
        this.updatedAt = updatedAt == null ? Instant.now() : updatedAt;
    }

    public static WalletAccount empty(String tenantId) {
        return new WalletAccount(tenantId, 0L, "USD", Instant.now());
    }

    public void credit(long amountCents) {
        if (amountCents <= 0) {
            throw new DomainInvariantException("WALLET_AMOUNT_INVALID", "Credit amount must be positive");
        }
        this.balanceCents = Math.addExact(this.balanceCents, amountCents);
        this.updatedAt = Instant.now();
    }

    public void debit(long amountCents) {
        if (amountCents <= 0) {
            throw new DomainInvariantException("WALLET_AMOUNT_INVALID", "Debit amount must be positive");
        }
        if (this.balanceCents < amountCents) {
            throw new DomainInvariantException(
                    "WALLET_INSUFFICIENT_BALANCE",
                    "Insufficient ESPACIO Wallet balance (available: " + this.balanceCents
                            + " cents, required: " + amountCents + " cents)"
            );
        }
        this.balanceCents -= amountCents;
        this.updatedAt = Instant.now();
    }

    public String tenantId() {
        return tenantId;
    }

    public long balanceCents() {
        return balanceCents;
    }

    public String currency() {
        return currency;
    }

    public Instant updatedAt() {
        return updatedAt;
    }
}
