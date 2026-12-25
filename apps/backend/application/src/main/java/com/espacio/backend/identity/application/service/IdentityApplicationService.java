package com.espacio.backend.identity.application.service;

import com.espacio.backend.catalog.domain.DomainInvariantException;
import com.espacio.backend.identity.application.port.in.AuthenticateUserUseCase;
import com.espacio.backend.identity.application.port.in.RegisterUserUseCase;
import com.espacio.backend.identity.application.port.out.LocalTokenIssuerPort;
import com.espacio.backend.identity.application.port.out.PasswordHasherPort;
import com.espacio.backend.identity.application.port.out.UserAccountRepositoryPort;
import com.espacio.backend.identity.domain.UserAccount;
import com.espacio.backend.identity.domain.UserRole;
import com.espacio.backend.shared.application.port.out.DomainAuditLogPort;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public final class IdentityApplicationService implements RegisterUserUseCase, AuthenticateUserUseCase {

    private static final int MIN_PASSWORD_LENGTH = 6;

    private final UserAccountRepositoryPort userAccountRepositoryPort;
    private final PasswordHasherPort passwordHasherPort;
    private final LocalTokenIssuerPort localTokenIssuerPort;
    private final DomainAuditLogPort domainAuditLogPort;

    public IdentityApplicationService(
            UserAccountRepositoryPort userAccountRepositoryPort,
            PasswordHasherPort passwordHasherPort,
            LocalTokenIssuerPort localTokenIssuerPort,
            DomainAuditLogPort domainAuditLogPort
    ) {
        this.userAccountRepositoryPort = Objects.requireNonNull(
                userAccountRepositoryPort, "userAccountRepositoryPort is required");
        this.passwordHasherPort = Objects.requireNonNull(
                passwordHasherPort, "passwordHasherPort is required");
        this.localTokenIssuerPort = Objects.requireNonNull(
                localTokenIssuerPort, "localTokenIssuerPort is required");
        this.domainAuditLogPort = domainAuditLogPort;
    }

    @Override
    public AuthResult register(RegisterCommand command) {
        Objects.requireNonNull(command, "command is required");
        String normalizedUsername = UserAccount.normalizeAndValidateUsername(command.username());
        if (command.password() == null || command.password().length() < MIN_PASSWORD_LENGTH) {
            throw new DomainInvariantException(
                    "PASSWORD_TOO_SHORT",
                    "Password must be at least " + MIN_PASSWORD_LENGTH + " characters"
            );
        }
        UserRole role = command.role() == null ? UserRole.TENANT : command.role();
        if (!role.isAllowedForSelfRegistration()) {
            throw new DomainInvariantException(
                    "INVALID_REGISTRATION_ROLE",
                    "Self-registration only supports TENANT or LANDLORD roles"
            );
        }
        if (userAccountRepositoryPort.existsByUsername(normalizedUsername)) {
            throw new DomainInvariantException(
                    "USERNAME_ALREADY_EXISTS",
                    "Username is already registered: " + normalizedUsername
            );
        }

        String hash = passwordHasherPort.hash(command.password());
        UserAccount account = UserAccount.register(UUID.randomUUID(), normalizedUsername, hash, role);
        UserAccount saved = userAccountRepositoryPort.save(account);
        LocalTokenIssuerPort.IssuedToken token = localTokenIssuerPort.issueToken(saved);

        if (domainAuditLogPort != null) {
            domainAuditLogPort.append(
                    "UserAccount",
                    saved.userId().toString(),
                    "USER_REGISTERED",
                    saved.userId().toString(),
                    Map.of("username", saved.username(), "role", saved.role().name())
            );
        }
        return new AuthResult(token.accessToken(), token.expiresAt(), saved);
    }

    @Override
    public AuthResult authenticate(LoginCommand command) {
        Objects.requireNonNull(command, "command is required");
        String normalizedUsername = UserAccount.normalizeAndValidateUsername(command.username());
        if (command.password() == null || command.password().isBlank()) {
            throw new DomainInvariantException("INVALID_CREDENTIALS", "Invalid username or password");
        }

        UserAccount account = userAccountRepositoryPort.findByUsername(normalizedUsername)
                .orElseThrow(() -> new DomainInvariantException(
                        "INVALID_CREDENTIALS",
                        "Invalid username or password"
                ));

        if (!passwordHasherPort.matches(command.password(), account.passwordHash())) {
            throw new DomainInvariantException("INVALID_CREDENTIALS", "Invalid username or password");
        }

        LocalTokenIssuerPort.IssuedToken token = localTokenIssuerPort.issueToken(account);
        if (domainAuditLogPort != null) {
            domainAuditLogPort.append(
                    "UserAccount",
                    account.userId().toString(),
                    "USER_LOGGED_IN",
                    account.userId().toString(),
                    Map.of("username", account.username(), "role", account.role().name())
            );
        }
        return new AuthResult(token.accessToken(), token.expiresAt(), account);
    }
}
