package com.espacio.backend.identity.infrastructure.adapter.in.web;

import com.espacio.backend.identity.application.port.in.AuthenticateUserUseCase;
import com.espacio.backend.identity.application.port.in.RegisterUserUseCase;
import com.espacio.backend.identity.domain.UserAccount;
import com.espacio.backend.identity.domain.UserRole;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Simple username + password registration and login endpoints issuing local HS256 JWTs.
 * Coexists with Keycloak OIDC RS256 tokens without requiring email verification.
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final RegisterUserUseCase registerUserUseCase;
    private final AuthenticateUserUseCase authenticateUserUseCase;

    public AuthController(
            RegisterUserUseCase registerUserUseCase,
            AuthenticateUserUseCase authenticateUserUseCase
    ) {
        this.registerUserUseCase = registerUserUseCase;
        this.authenticateUserUseCase = authenticateUserUseCase;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        UserRole role = request.role() == null ? UserRole.TENANT : request.role();
        RegisterUserUseCase.AuthResult result = registerUserUseCase.register(
                new RegisterUserUseCase.RegisterCommand(request.username(), request.password(), role)
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(AuthResponse.from(result));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        RegisterUserUseCase.AuthResult result = authenticateUserUseCase.authenticate(
                new AuthenticateUserUseCase.LoginCommand(request.username(), request.password())
        );
        return ResponseEntity.ok(AuthResponse.from(result));
    }

    @GetMapping("/me")
    public ResponseEntity<MeResponse> me(Authentication authentication) {
        String userId = authentication.getName();
        String username = userId;
        if (authentication instanceof JwtAuthenticationToken jwtAuth) {
            Jwt jwt = jwtAuth.getToken();
            userId = jwt.getSubject();
            String preferred = jwt.getClaimAsString("preferred_username");
            username = (preferred != null && !preferred.isBlank()) ? preferred : userId;
        }
        List<String> roles = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .toList();
        return ResponseEntity.ok(new MeResponse(userId, username, roles));
    }

    public record RegisterRequest(
            @NotBlank String username,
            @NotBlank String password,
            UserRole role
    ) {}

    public record LoginRequest(
            @NotBlank String username,
            @NotBlank String password
    ) {}

    public record UserSummary(
            UUID userId,
            String username,
            String role,
            Instant createdAt
    ) {
        static UserSummary from(UserAccount account) {
            return new UserSummary(account.userId(), account.username(), account.role().name(), account.createdAt());
        }
    }

    public record AuthResponse(
            String accessToken,
            String tokenType,
            Instant expiresAt,
            UserSummary user
    ) {
        static AuthResponse from(RegisterUserUseCase.AuthResult result) {
            return new AuthResponse(
                    result.accessToken(),
                    "Bearer",
                    result.expiresAt(),
                    UserSummary.from(result.user())
            );
        }
    }

    public record MeResponse(
            String userId,
            String username,
            List<String> roles
    ) {}
}
