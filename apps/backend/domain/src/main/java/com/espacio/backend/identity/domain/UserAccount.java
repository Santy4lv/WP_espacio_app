package com.espacio.backend.identity.domain;

import com.espacio.backend.catalog.domain.DomainInvariantException;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Pure domain aggregate for local ESPACIO accounts (username + password hash, zero email PII required).
 */
public final class UserAccount {

    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[a-z0-9._-]{3,32}$");

    private final UUID userId;
    private final String username;
    private final String passwordHash;
    private final UserRole role;
    private final Instant createdAt;
    private final Instant updatedAt;

    public UserAccount(
            UUID userId,
            String username,
            String passwordHash,
            UserRole role,
            Instant createdAt,
            Instant updatedAt
    ) {
        this.userId = Objects.requireNonNull(userId, "userId is required");
        this.username = normalizeAndValidateUsername(username);
        if (passwordHash == null || passwordHash.isBlank()) {
            throw new DomainInvariantException("PASSWORD_HASH_REQUIRED", "Password hash must not be blank");
        }
        this.passwordHash = passwordHash;
        this.role = Objects.requireNonNull(role, "role is required");
        this.createdAt = createdAt == null ? Instant.now() : createdAt;
        this.updatedAt = updatedAt == null ? this.createdAt : updatedAt;
    }

    public static UserAccount register(UUID userId, String username, String passwordHash, UserRole role) {
        if (role == null || !role.isAllowedForSelfRegistration()) {
            throw new DomainInvariantException(
                    "INVALID_REGISTRATION_ROLE",
                    "Self-registration only supports TENANT or LANDLORD roles"
            );
        }
        Instant now = Instant.now();
        return new UserAccount(userId, username, passwordHash, role, now, now);
    }

    public static String normalizeAndValidateUsername(String rawUsername) {
        if (rawUsername == null || rawUsername.isBlank()) {
            throw new DomainInvariantException("USERNAME_INVALID", "Username is required");
        }
        String normalized = rawUsername.trim().toLowerCase(Locale.ROOT);
        if (!USERNAME_PATTERN.matcher(normalized).matches()) {
            throw new DomainInvariantException(
                    "USERNAME_INVALID",
                    "Username must be 3-32 characters using lowercase letters, numbers, '.', '_' or '-'"
            );
        }
        return normalized;
    }

    public UUID userId() {
        return userId;
    }

    public String username() {
        return username;
    }

    public String passwordHash() {
        return passwordHash;
    }

    public UserRole role() {
        return role;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }
}
