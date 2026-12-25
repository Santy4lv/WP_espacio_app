package com.espacio.backend.identity.application.port.in;

import com.espacio.backend.identity.domain.UserAccount;
import com.espacio.backend.identity.domain.UserRole;
import java.time.Instant;

public interface RegisterUserUseCase {

    record RegisterCommand(String username, String password, UserRole role) {}

    record AuthResult(String accessToken, Instant expiresAt, UserAccount user) {}

    AuthResult register(RegisterCommand command);
}
