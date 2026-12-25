package com.espacio.backend.scheduling.application.service;

import com.espacio.backend.catalog.application.port.out.PropertyRepositoryPort;
import com.espacio.backend.catalog.domain.DomainInvariantException;
import com.espacio.backend.scheduling.application.port.in.CheckInVisitUseCase;
import com.espacio.backend.scheduling.application.port.in.CreateTimeSlotUseCase;
import com.espacio.backend.scheduling.application.port.in.ListTimeSlotsUseCase;
import com.espacio.backend.scheduling.application.port.in.ManageVisitRequestUseCase;
import com.espacio.backend.scheduling.application.port.in.ScheduleVisitUseCase;
import com.espacio.backend.scheduling.application.port.out.TimeSlotRepositoryPort;
import com.espacio.backend.scheduling.application.port.out.VisitLockPort;
import com.espacio.backend.scheduling.application.port.out.VisitRequestRepositoryPort;
import com.espacio.backend.scheduling.domain.TimeSlot;
import com.espacio.backend.scheduling.domain.TimeSlotStatus;
import com.espacio.backend.scheduling.domain.VisitRequest;
import com.espacio.backend.scheduling.domain.VisitStatus;
import com.espacio.backend.shared.application.port.out.DomainAuditLogPort;
import com.espacio.backend.shared.domain.AuditMetadata;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

public final class SchedulingApplicationService implements
        ManageVisitRequestUseCase,
        CreateTimeSlotUseCase,
        ListTimeSlotsUseCase,
        ScheduleVisitUseCase,
        CheckInVisitUseCase {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private static final DateTimeFormatter SLOT_TIME_FMT = DateTimeFormatter.ofPattern("HHmm");
    private static final Set<VisitStatus> TERMINAL_VISIT_STATUSES = EnumSet.of(
            VisitStatus.CHECKED_IN,
            VisitStatus.CANCELLED_BY_TENANT,
            VisitStatus.CANCELLED_BY_LANDLORD,
            VisitStatus.CANCELLED_BY_CLOSURE,
            VisitStatus.LANDLORD_NO_SHOW,
            VisitStatus.EXPIRED,
            VisitStatus.DELETED
    );

    private final TimeSlotRepositoryPort timeSlotRepositoryPort;
    private final VisitRequestRepositoryPort visitRequestRepositoryPort;
    private final VisitLockPort visitLockPort;
    private final PropertyRepositoryPort propertyRepositoryPort;
    private final DomainAuditLogPort domainAuditLogPort;

    public SchedulingApplicationService(
            TimeSlotRepositoryPort timeSlotRepositoryPort,
            VisitRequestRepositoryPort visitRequestRepositoryPort,
            VisitLockPort visitLockPort,
            PropertyRepositoryPort propertyRepositoryPort,
            DomainAuditLogPort domainAuditLogPort
    ) {
        this.timeSlotRepositoryPort = Objects.requireNonNull(
                timeSlotRepositoryPort, "timeSlotRepositoryPort is required");
        this.visitRequestRepositoryPort = Objects.requireNonNull(
                visitRequestRepositoryPort, "visitRequestRepositoryPort is required");
        this.visitLockPort = Objects.requireNonNull(visitLockPort, "visitLockPort is required");
        this.propertyRepositoryPort = Objects.requireNonNull(
                propertyRepositoryPort, "propertyRepositoryPort is required");
        this.domainAuditLogPort = domainAuditLogPort;
    }

    @Override
    public VisitRequest scheduleVisit(ScheduleVisitCommand command) {
        Objects.requireNonNull(command, "command is required");
        propertyRepositoryPort.findById(command.propertyId())
                .filter(p -> !p.isDeleted())
                .orElseThrow(() -> new DomainInvariantException(
                        "PROPERTY_NOT_FOUND",
                        "Cannot schedule visit for missing or deleted property: " + command.propertyId()
                ));

        if (command.slotStartAt().isBefore(Instant.now())) {
            throw new DomainInvariantException(
                    "VISIT_PAST_DATE_INVALID",
                    "Visit start time must not be in the past"
            );
        }

        VisitRequest visit = new VisitRequest(
                UUID.randomUUID(),
                command.propertyId(),
                command.tenantId(),
                command.visitorName(),
                command.slotStartAt(),
                command.slotEndAt(),
                command.notes(),
                VisitStatus.REQUESTED,
                AuditMetadata.create(command.tenantId())
        );
        VisitRequest saved = visitRequestRepositoryPort.save(visit);
        recordAudit(saved.visitId().toString(), "VISIT_SCHEDULED", command.tenantId(), Map.of("propertyId", saved.propertyId().toString()));
        return saved;
    }

    @Override
    public VisitRequest getVisit(UUID visitId) {
        return loadOrThrow(visitId);
    }

    @Override
    public List<VisitRequest> listVisits(UUID propertyId) {
        if (propertyId != null) {
            return visitRequestRepositoryPort.findByPropertyIdActive(propertyId);
        }
        return visitRequestRepositoryPort.findAllActive();
    }

    @Override
    public VisitRequest updateVisit(UpdateVisitCommand command) {
        Objects.requireNonNull(command, "command is required");
        VisitRequest visit = loadOrThrow(command.visitId());
        if (isTerminalStatus(visit.status())) {
            throw new DomainInvariantException(
                    "VISIT_STATUS_TRANSITION_INVALID",
                    "Visit cannot be modified from terminal status: " + visit.status()
            );
        }
        if (command.status() != null && !isAllowedTransition(visit.status(), command.status())) {
            throw new DomainInvariantException(
                    "VISIT_STATUS_TRANSITION_INVALID",
                    "Invalid visit status transition: " + visit.status() + " -> " + command.status()
            );
        }
        visit.updateScheduleOrStatus(command.slotStartAt(), command.slotEndAt(), command.status(), command.actorId());
        VisitRequest saved = visitRequestRepositoryPort.save(visit);
        recordAudit(saved.visitId().toString(), "VISIT_UPDATED", command.actorId(), Map.of("status", saved.status().name()));
        return saved;
    }

    @Override
    public VisitRequest softDeleteVisit(UUID visitId, String actorId) {
        VisitRequest visit = loadOrThrow(visitId);
        visit.softDelete(actorId);
        VisitRequest saved = visitRequestRepositoryPort.save(visit);
        recordAudit(saved.visitId().toString(), "VISIT_SOFT_DELETED", actorId, Map.of("status", saved.status().name()));
        return saved;
    }

    @Override
    public TimeSlot createTimeSlot(UUID propertyId, LocalDate date, String slot) {
        propertyRepositoryPort.findById(propertyId)
                .filter(p -> !p.isDeleted())
                .orElseThrow(() -> new DomainInvariantException(
                        "PROPERTY_NOT_FOUND",
                        "Cannot create time slot for missing or deleted property: " + propertyId
                ));
        if (date.isBefore(LocalDate.now(ZoneOffset.UTC))) {
            throw new DomainInvariantException(
                    "TIME_SLOT_PAST_DATE_INVALID",
                    "Time slot date must not be in the past"
            );
        }
        resolveSlotBounds(date, slot); // validates HHmm-HHmm format and end > start
        boolean duplicate = timeSlotRepositoryPort.findByPropertyId(propertyId).stream()
                .anyMatch(existing -> existing.date().equals(date) && existing.slot().equals(slot));
        if (duplicate) {
            throw new DomainInvariantException(
                    "TIME_SLOT_DUPLICATE",
                    "A time slot already exists for this property, date, and slot: " + slot
            );
        }
        TimeSlot timeSlot = new TimeSlot(UUID.randomUUID(), propertyId, date, slot, TimeSlotStatus.AVAILABLE);
        return timeSlotRepositoryPort.save(timeSlot);
    }

    @Override
    public List<TimeSlot> listTimeSlots(UUID propertyId) {
        return timeSlotRepositoryPort.findByPropertyId(propertyId);
    }

    @Override
    public VisitRequest acquireLockAndCreateVisit(UUID timeSlotId, UUID tenantId) {
        if (tenantId == null) {
            throw new DomainInvariantException(
                    "TENANT_ID_REQUIRED",
                    "A valid tenant identifier is required to request a visit"
            );
        }
        TimeSlot timeSlot = timeSlotRepositoryPort.findById(timeSlotId)
                .orElseThrow(() -> new DomainInvariantException(
                        "TIME_SLOT_NOT_FOUND",
                        "TimeSlot not found: " + timeSlotId
                ));

        propertyRepositoryPort.findById(timeSlot.propertyId())
                .filter(p -> !p.isDeleted())
                .orElseThrow(() -> new DomainInvariantException(
                        "PROPERTY_NOT_FOUND",
                        "Cannot schedule visit for missing or deleted property: " + timeSlot.propertyId()
                ));

        if (timeSlot.status() == TimeSlotStatus.BOOKED
                || timeSlot.status() == TimeSlotStatus.CANCELLED
                || timeSlot.status() == TimeSlotStatus.LOCKED) {
            throw new DomainInvariantException(
                    "INV_03_SLOT_LOCKED",
                    "TimeSlot '" + timeSlotId + "' is no longer available for booking."
            );
        }

        UUID visitRequestId = UUID.randomUUID();
        String holderToken = tenantId + ":" + visitRequestId;
        boolean acquired = visitLockPort.tryAcquire(
                timeSlot.propertyId(),
                timeSlot.date(),
                timeSlot.slot(),
                holderToken
        );

        if (!acquired) {
            throw new DomainInvariantException(
                    "INV_03_SLOT_LOCKED",
                    "TimeSlot '" + timeSlotId + "' is currently held by another checkout session for "
                            + visitLockPort.lockTtlMinutes() + " minutes."
            );
        }

        timeSlotRepositoryPort.save(new TimeSlot(
                timeSlot.timeSlotId(),
                timeSlot.propertyId(),
                timeSlot.date(),
                timeSlot.slot(),
                TimeSlotStatus.LOCKED
        ));

        Instant lockExpiresAt = Instant.now().plusSeconds(visitLockPort.lockTtlSeconds());
        String lockKey = visitLockPort.buildLockKey(timeSlot.propertyId(), timeSlot.date(), timeSlot.slot());
        Instant[] bounds = resolveSlotBounds(timeSlot.date(), timeSlot.slot());

        VisitRequest visitRequest = VisitRequest.forLockedTimeSlot(
                visitRequestId,
                timeSlot.timeSlotId(),
                timeSlot.propertyId(),
                tenantId,
                bounds[0],
                bounds[1],
                VisitStatus.PENDING_PAYMENT,
                visitLockPort.lockTtlMinutes(),
                lockKey,
                lockExpiresAt
        );
        VisitRequest saved = visitRequestRepositoryPort.save(visitRequest);
        recordAudit(
                saved.visitId().toString(),
                "VISIT_LOCK_ACQUIRED",
                tenantId.toString(),
                Map.of("timeSlotId", timeSlot.timeSlotId().toString(), "lockKey", lockKey)
        );
        return saved;
    }

    private static boolean isTerminalStatus(VisitStatus status) {
        return status != null && TERMINAL_VISIT_STATUSES.contains(status);
    }

    private static boolean isAllowedTransition(VisitStatus current, VisitStatus next) {
        if (current == next) {
            return true;
        }
        return switch (current) {
            case PENDING_PAYMENT -> Set.of(
                    VisitStatus.REQUESTED,
                    VisitStatus.CONFIRMED,
                    VisitStatus.CANCELLED_BY_TENANT,
                    VisitStatus.CANCELLED_BY_CLOSURE,
                    VisitStatus.EXPIRED
            ).contains(next);
            case REQUESTED -> Set.of(
                    VisitStatus.CONFIRMED,
                    VisitStatus.CANCELLED_BY_TENANT,
                    VisitStatus.CANCELLED_BY_LANDLORD,
                    VisitStatus.CANCELLED_BY_CLOSURE,
                    VisitStatus.EXPIRED
            ).contains(next);
            case CONFIRMED -> Set.of(
                    VisitStatus.CHECKED_IN,
                    VisitStatus.CANCELLED_BY_TENANT,
                    VisitStatus.CANCELLED_BY_LANDLORD,
                    VisitStatus.CANCELLED_BY_CLOSURE,
                    VisitStatus.LANDLORD_NO_SHOW,
                    VisitStatus.EXPIRED
            ).contains(next);
            default -> false;
        };
    }

    private static Instant[] resolveSlotBounds(LocalDate date, String slot) {
        if (slot == null || !slot.contains("-")) {
            throw new DomainInvariantException("TIME_SLOT_FORMAT_INVALID", "Time slot must use HHmm-HHmm format");
        }
        String[] parts = slot.split("-", 2);
        if (parts[0].length() != 4 || parts[1].length() != 4) {
            throw new DomainInvariantException("TIME_SLOT_FORMAT_INVALID", "Time slot must use HHmm-HHmm format");
        }
        try {
            LocalTime start = LocalTime.parse(parts[0], SLOT_TIME_FMT);
            LocalTime end = LocalTime.parse(parts[1], SLOT_TIME_FMT);
            Instant startAt = date.atTime(start).toInstant(ZoneOffset.UTC);
            Instant endAt = date.atTime(end).toInstant(ZoneOffset.UTC);
            if (!endAt.isAfter(startAt)) {
                throw new DomainInvariantException("TIME_SLOT_RANGE_INVALID", "Time slot end time must be after start time");
            }
            return new Instant[] { startAt, endAt };
        } catch (DomainInvariantException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new DomainInvariantException("TIME_SLOT_FORMAT_INVALID", "Time slot must use HHmm-HHmm format");
        }
    }

    private VisitRequest loadOrThrow(UUID visitId) {
        VisitRequest visit = visitRequestRepositoryPort.findById(visitId)
                .orElseThrow(() -> new DomainInvariantException(
                        "VISIT_NOT_FOUND",
                        "VisitRequest not found: " + visitId
                ));
        if (visit.isDeleted()) {
            throw new DomainInvariantException(
                    "VISIT_DELETED",
                    "VisitRequest is deleted: " + visitId
            );
        }
        return visit;
    }

    @Override
    public VisitRequest confirmVisitAndIssueQr(UUID visitId, String actorId) {
        VisitRequest visit = loadOrThrow(visitId);
        if (visit.status() == VisitStatus.CHECKED_IN) {
            return visit;
        }
        String rawToken = visit.checkInToken();
        if (rawToken == null || rawToken.isBlank()) {
            byte[] entropy = new byte[18];
            SECURE_RANDOM.nextBytes(entropy);
            rawToken = "ESPQR-" + Base64.getUrlEncoder().withoutPadding().encodeToString(entropy);
        }
        String hash = sha256Hex(rawToken);
        visit.confirmWithQrPass(rawToken, hash, actorId);
        VisitRequest saved = visitRequestRepositoryPort.save(visit);
        recordAudit(saved.visitId().toString(), "VISIT_QR_ISSUED", actorId, Map.of("status", saved.status().name()));
        return saved;
    }

    @Override
    public VisitRequest checkInWithQr(UUID visitId, String rawToken, String actorId) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new DomainInvariantException("QR_TOKEN_INVALID", "QR check-in token is required");
        }
        VisitRequest visit = loadOrThrow(visitId);
        visit.verifyQrAndCheckIn(sha256Hex(rawToken.trim()), actorId);
        VisitRequest saved = visitRequestRepositoryPort.save(visit);
        recordAudit(saved.visitId().toString(), "VISIT_CHECKED_IN_QR", actorId, Map.of("status", saved.status().name()));
        return saved;
    }

    private static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }

    private void recordAudit(String aggregateId, String eventType, String actorId, Map<String, Object> metadata) {
        if (domainAuditLogPort != null) {
            domainAuditLogPort.append("VisitRequest", aggregateId, eventType, actorId, metadata);
        }
    }
}
