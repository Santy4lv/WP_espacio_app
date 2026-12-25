package com.espacio.backend.scheduling.infrastructure.adapter.out;

import com.espacio.backend.scheduling.application.port.out.VisitLockPort;
import com.espacio.backend.scheduling.lock.TimeSlotLockKey;
import com.espacio.backend.scheduling.lock.TimeSlotLockPolicy;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory VisitLockPort fallback used strictly in standalone local demo mode
 * when Redis is not running (`espacio.scheduling.redis-lock-enabled=false`).
 */
public class InMemoryVisitLockAdapter implements VisitLockPort {

    private final Map<String, Instant> lockExpirations = new ConcurrentHashMap<>();

    @Override
    public boolean tryAcquire(UUID propertyId, LocalDate date, String slot, String holderToken) {
        String key = buildLockKey(propertyId, date, slot);
        Instant now = Instant.now();
        boolean[] acquired = { false };
        lockExpirations.compute(key, (k, existingExpiry) -> {
            if (existingExpiry == null || existingExpiry.isBefore(now)) {
                acquired[0] = true;
                return now.plusSeconds(lockTtlSeconds());
            }
            return existingExpiry;
        });
        return acquired[0];
    }

    @Override
    public int lockTtlMinutes() {
        return TimeSlotLockPolicy.TTL_MINUTES;
    }

    @Override
    public long lockTtlSeconds() {
        return TimeSlotLockPolicy.TTL_SECONDS;
    }

    @Override
    public String buildLockKey(UUID propertyId, LocalDate date, String slot) {
        return new TimeSlotLockKey(propertyId, date, slot).asRedisKey();
    }
}
