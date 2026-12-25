package com.espacio.backend.scheduling.domain;

import com.espacio.backend.catalog.domain.DomainInvariantException;
import com.espacio.backend.shared.domain.AuditMetadata;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * VisitRequest aggregate for scheduling property visits with audit, soft-delete, and Redis lock support.
 */
public final class VisitRequest {

    private final UUID visitId;
    private final UUID timeSlotId;
    private final UUID propertyId;
    private final String tenantId;
    private final String visitorName;
    private final String notes;
    private Instant slotStartAt;
    private Instant slotEndAt;
    private VisitStatus status;
    private final int lockTtlMinutes;
    private final String lockKey;
    private final Instant lockExpiresAt;
    private String checkInTokenHash;
    private String checkInToken;
    private AuditMetadata audit;

    public VisitRequest(
            UUID visitId,
            UUID propertyId,
            String tenantId,
            String visitorName,
            Instant slotStartAt,
            Instant slotEndAt,
            String notes,
            VisitStatus status,
            AuditMetadata audit
    ) {
        this(
                visitId,
                null,
                propertyId,
                tenantId,
                visitorName,
                slotStartAt,
                slotEndAt,
                notes,
                status,
                0,
                null,
                null,
                audit
        );
    }

    private VisitRequest(
            UUID visitId,
            UUID timeSlotId,
            UUID propertyId,
            String tenantId,
            String visitorName,
            Instant slotStartAt,
            Instant slotEndAt,
            String notes,
            VisitStatus status,
            int lockTtlMinutes,
            String lockKey,
            Instant lockExpiresAt,
            AuditMetadata audit
    ) {
        this.visitId = Objects.requireNonNull(visitId, "visitId is required");
        this.timeSlotId = timeSlotId;
        this.propertyId = Objects.requireNonNull(propertyId, "propertyId is required");
        this.tenantId = Objects.requireNonNull(tenantId, "tenantId is required");
        this.visitorName = visitorName == null || visitorName.isBlank() ? "Tenant" : visitorName;
        this.slotStartAt = Objects.requireNonNull(slotStartAt, "slotStartAt is required");
        this.slotEndAt = Objects.requireNonNull(slotEndAt, "slotEndAt is required");
        if (!slotEndAt.isAfter(slotStartAt)) {
            throw new DomainInvariantException("VISIT_SLOT_INVALID", "slotEndAt must be after slotStartAt");
        }
        this.notes = notes == null ? "" : notes;
        this.status = Objects.requireNonNull(status, "status is required");
        this.lockTtlMinutes = lockTtlMinutes;
        this.lockKey = lockKey;
        this.lockExpiresAt = lockExpiresAt;
        this.audit = audit == null ? AuditMetadata.create(tenantId) : audit;
    }

    public static VisitRequest forLockedTimeSlot(
            UUID visitId,
            UUID timeSlotId,
            UUID propertyId,
            UUID tenantId,
            Instant slotStartAt,
            Instant slotEndAt,
            VisitStatus status,
            int lockTtlMinutes,
            String lockKey,
            Instant lockExpiresAt
    ) {
        Objects.requireNonNull(timeSlotId, "timeSlotId is required");
        Objects.requireNonNull(tenantId, "tenantId is required");
        Objects.requireNonNull(lockKey, "lockKey is required");
        Objects.requireNonNull(lockExpiresAt, "lockExpiresAt is required");
        if (lockTtlMinutes <= 0) {
            throw new IllegalArgumentException("lockTtlMinutes must be positive");
        }
        String tenantIdStr = tenantId.toString();
        return new VisitRequest(
                visitId,
                timeSlotId,
                propertyId,
                tenantIdStr,
                "Tenant",
                slotStartAt,
                slotEndAt,
                "",
                status,
                lockTtlMinutes,
                lockKey,
                lockExpiresAt,
                AuditMetadata.create(tenantIdStr)
        );
    }

    /**
     * Reconstructs a persisted VisitRequest from storage without generating new audit timestamps.
     */
    public static VisitRequest rehydrate(
            UUID visitId,
            UUID timeSlotId,
            UUID propertyId,
            String tenantId,
            String visitorName,
            Instant slotStartAt,
            Instant slotEndAt,
            String notes,
            VisitStatus status,
            int lockTtlMinutes,
            String lockKey,
            Instant lockExpiresAt,
            AuditMetadata audit
    ) {
        return new VisitRequest(
                visitId,
                timeSlotId,
                propertyId,
                tenantId,
                visitorName,
                slotStartAt,
                slotEndAt,
                notes,
                status,
                lockTtlMinutes,
                lockKey,
                lockExpiresAt,
                audit
        );
    }

    public void updateScheduleOrStatus(
            Instant newStartAt,
            Instant newEndAt,
            VisitStatus newStatus,
            String actorId
    ) {
        if (isDeleted()) {
            throw new DomainInvariantException("VISIT_DELETED", "VisitRequest has been logically deleted: " + visitId);
        }
        if (newStartAt != null && newEndAt != null) {
            if (!newEndAt.isAfter(newStartAt)) {
                throw new DomainInvariantException("VISIT_SLOT_INVALID", "slotEndAt must be after slotStartAt");
            }
            this.slotStartAt = newStartAt;
            this.slotEndAt = newEndAt;
        }
        if (newStatus != null && newStatus != VisitStatus.DELETED) {
            this.status = newStatus;
        }
        this.audit = this.audit.touch(actorId);
    }

    public void confirmWithQrPass(String rawToken, String sha256TokenHash, String actorId) {
        if (isDeleted()) {
            throw new DomainInvariantException("VISIT_DELETED", "VisitRequest has been logically deleted: " + visitId);
        }
        if (this.status == VisitStatus.CHECKED_IN) {
            return;
        }
        if (this.status != VisitStatus.PENDING_PAYMENT
                && this.status != VisitStatus.REQUESTED
                && this.status != VisitStatus.CONFIRMED) {
            throw new DomainInvariantException(
                    "VISIT_STATUS_TRANSITION_INVALID",
                    "Cannot confirm visit from status: " + this.status
            );
        }
        if (sha256TokenHash == null || sha256TokenHash.isBlank()) {
            throw new DomainInvariantException("QR_TOKEN_INVALID", "QR check-in token hash must not be blank");
        }
        this.status = VisitStatus.CONFIRMED;
        this.checkInToken = rawToken;
        this.checkInTokenHash = sha256TokenHash;
        this.audit = this.audit.touch(actorId);
    }

    public void verifyQrAndCheckIn(String candidateHash, String actorId) {
        if (isDeleted()) {
            throw new DomainInvariantException("VISIT_DELETED", "VisitRequest has been logically deleted: " + visitId);
        }
        if (this.status == VisitStatus.CHECKED_IN) {
            return;
        }
        if (this.status != VisitStatus.CONFIRMED) {
            throw new DomainInvariantException(
                    "VISIT_NOT_CONFIRMED",
                    "Visit must be CONFIRMED with a deposit before QR check-in (current: " + this.status + ")"
            );
        }
        if (this.checkInTokenHash == null || candidateHash == null
                || !this.checkInTokenHash.equalsIgnoreCase(candidateHash.trim())) {
            throw new DomainInvariantException(
                    "QR_TOKEN_MISMATCH",
                    "The provided QR check-in token is invalid for this visit"
            );
        }
        this.status = VisitStatus.CHECKED_IN;
        this.audit = this.audit.touch(actorId);
    }

    public void restoreCheckInTokenHash(String sha256TokenHash) {
        this.checkInTokenHash = sha256TokenHash;
    }

    public void softDelete(String actorId) {
        if (isDeleted()) {
            return;
        }
        this.status = VisitStatus.DELETED;
        this.audit = this.audit.softDelete(actorId);
    }

    public boolean isDeleted() {
        return status == VisitStatus.DELETED || audit.isDeleted();
    }

    public UUID visitId() {
        return visitId;
    }

    public UUID visitRequestId() {
        return visitId;
    }

    public UUID timeSlotId() {
        return timeSlotId;
    }

    public UUID propertyId() {
        return propertyId;
    }

    public String tenantId() {
        return tenantId;
    }

    public String visitorName() {
        return visitorName;
    }

    public Instant slotStartAt() {
        return slotStartAt;
    }

    public Instant slotEndAt() {
        return slotEndAt;
    }

    public String notes() {
        return notes;
    }

    public VisitStatus status() {
        return status;
    }

    public int lockTtlMinutes() {
        return lockTtlMinutes;
    }

    public String lockKey() {
        return lockKey;
    }

    public Instant lockExpiresAt() {
        return lockExpiresAt;
    }

    public String checkInTokenHash() {
        return checkInTokenHash;
    }

    public String checkInToken() {
        return checkInToken;
    }

    public AuditMetadata audit() {
        return audit;
    }
}
