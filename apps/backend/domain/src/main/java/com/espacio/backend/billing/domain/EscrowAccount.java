package com.espacio.backend.billing.domain;

import com.espacio.backend.catalog.domain.DomainInvariantException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Pure domain aggregate for attendance deposit escrow with fee-on-topup calculation
 * (e.g., 2% Deuna processing fee charged once on deposit, $0.00 fee on internal wallet reuse/return).
 */
public final class EscrowAccount {

    public static final int DEFAULT_DEUNA_FEE_BPS = 200; // 2.00%

    private final UUID escrowAccountId;
    private final UUID visitId;
    private final UUID propertyId;
    private final String tenantId;
    private final long depositAmountCents;
    private final long processingFeeCents;
    private final long totalChargedCents;
    private final String currency;
    private EscrowStatus status;
    private final String provider;
    private final PaymentMethodType paymentMethod;
    private final String paymentReference;
    private final String qrPayload;
    private final String paymentLink;
    private final String uniqueCode;
    private final Instant codeExpiresAt;
    private final String mode;
    private final String idempotencyKey;
    private final Instant createdAt;
    private Instant heldAt;
    private Instant settledAt;

    public EscrowAccount(
            UUID escrowAccountId,
            UUID visitId,
            UUID propertyId,
            String tenantId,
            long depositAmountCents,
            long processingFeeCents,
            String currency,
            EscrowStatus status,
            String provider,
            PaymentMethodType paymentMethod,
            String paymentReference,
            String qrPayload,
            String paymentLink,
            String uniqueCode,
            Instant codeExpiresAt,
            String mode,
            String idempotencyKey,
            Instant createdAt,
            Instant heldAt,
            Instant settledAt
    ) {
        this.escrowAccountId = Objects.requireNonNull(escrowAccountId, "escrowAccountId is required");
        this.visitId = Objects.requireNonNull(visitId, "visitId is required");
        this.propertyId = Objects.requireNonNull(propertyId, "propertyId is required");
        if (tenantId == null || tenantId.isBlank()) {
            throw new DomainInvariantException("TENANT_ID_REQUIRED", "tenantId is required for escrow");
        }
        this.tenantId = tenantId;
        if (depositAmountCents <= 0) {
            throw new DomainInvariantException("ESCROW_AMOUNT_INVALID", "depositAmountCents must be positive");
        }
        if (processingFeeCents < 0) {
            throw new DomainInvariantException("ESCROW_FEE_INVALID", "processingFeeCents cannot be negative");
        }
        this.depositAmountCents = depositAmountCents;
        this.processingFeeCents = processingFeeCents;
        this.totalChargedCents = depositAmountCents + processingFeeCents;
        this.currency = (currency == null || currency.isBlank()) ? "USD" : currency.toUpperCase();
        this.status = Objects.requireNonNull(status, "status is required");
        this.provider = (provider == null || provider.isBlank()) ? "DEUNA" : provider.toUpperCase();
        this.paymentMethod = Objects.requireNonNull(paymentMethod, "paymentMethod is required");
        this.paymentReference = Objects.requireNonNull(paymentReference, "paymentReference is required");
        this.qrPayload = qrPayload;
        this.paymentLink = paymentLink;
        this.uniqueCode = uniqueCode;
        this.codeExpiresAt = codeExpiresAt;
        this.mode = (mode == null || mode.isBlank()) ? "simulated" : mode;
        this.idempotencyKey = Objects.requireNonNull(idempotencyKey, "idempotencyKey is required");
        this.createdAt = createdAt == null ? Instant.now() : createdAt;
        this.heldAt = heldAt;
        this.settledAt = settledAt;
    }

    /**
     * Computes exact processing fee in integer cents using half-up rounding.
     * Example: 1000 cents ($10.00) * 200 bps (2%) = 20 cents ($0.20).
     */
    public static long computeProcessingFeeCents(long depositAmountCents, int feeBps) {
        if (depositAmountCents <= 0) {
            throw new DomainInvariantException("ESCROW_AMOUNT_INVALID", "depositAmountCents must be positive");
        }
        if (feeBps <= 0) {
            return 0L;
        }
        return BigDecimal.valueOf(depositAmountCents)
                .multiply(BigDecimal.valueOf(feeBps))
                .divide(BigDecimal.valueOf(10_000L), 0, RoundingMode.HALF_UP)
                .longValueExact();
    }

    public void markHeld() {
        if (this.status == EscrowStatus.HELD) {
            return;
        }
        if (this.status != EscrowStatus.PENDING_PAYMENT) {
            throw new DomainInvariantException(
                    "ESCROW_TRANSITION_INVALID",
                    "Cannot mark escrow as HELD from status: " + this.status
            );
        }
        this.status = EscrowStatus.HELD;
        this.heldAt = Instant.now();
    }

    public void returnToWallet() {
        if (this.status == EscrowStatus.REFUNDED_TO_WALLET) {
            return;
        }
        if (this.status != EscrowStatus.HELD) {
            throw new DomainInvariantException(
                    "ESCROW_TRANSITION_INVALID",
                    "Only HELD escrow can be returned to ESPACIO Wallet (current: " + this.status + ")"
            );
        }
        this.status = EscrowStatus.REFUNDED_TO_WALLET;
        this.settledAt = Instant.now();
    }

    public void refundToBank() {
        if (this.status == EscrowStatus.REFUNDED_100) {
            return;
        }
        if (this.status != EscrowStatus.HELD) {
            throw new DomainInvariantException(
                    "ESCROW_TRANSITION_INVALID",
                    "Only HELD escrow can be refunded to bank (current: " + this.status + ")"
            );
        }
        this.status = EscrowStatus.REFUNDED_100;
        this.settledAt = Instant.now();
    }

    public void voidPending() {
        if (this.status != EscrowStatus.PENDING_PAYMENT) {
            throw new DomainInvariantException(
                    "ESCROW_TRANSITION_INVALID",
                    "Only PENDING_PAYMENT escrow can be voided (current: " + this.status + ")"
            );
        }
        this.status = EscrowStatus.VOIDED;
        this.settledAt = Instant.now();
    }

    public UUID escrowAccountId() {
        return escrowAccountId;
    }

    public UUID visitId() {
        return visitId;
    }

    public UUID propertyId() {
        return propertyId;
    }

    public String tenantId() {
        return tenantId;
    }

    public long depositAmountCents() {
        return depositAmountCents;
    }

    public long processingFeeCents() {
        return processingFeeCents;
    }

    public long totalChargedCents() {
        return totalChargedCents;
    }

    public String currency() {
        return currency;
    }

    public EscrowStatus status() {
        return status;
    }

    public String provider() {
        return provider;
    }

    public PaymentMethodType paymentMethod() {
        return paymentMethod;
    }

    public String paymentReference() {
        return paymentReference;
    }

    public String qrPayload() {
        return qrPayload;
    }

    public String paymentLink() {
        return paymentLink;
    }

    public String uniqueCode() {
        return uniqueCode;
    }

    public Instant codeExpiresAt() {
        return codeExpiresAt;
    }

    public String mode() {
        return mode;
    }

    public String idempotencyKey() {
        return idempotencyKey;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant heldAt() {
        return heldAt;
    }

    public Instant settledAt() {
        return settledAt;
    }
}
