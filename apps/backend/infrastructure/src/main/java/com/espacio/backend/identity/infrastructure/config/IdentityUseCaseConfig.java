package com.espacio.backend.identity.infrastructure.config;

import com.espacio.backend.identity.application.port.out.LocalTokenIssuerPort;
import com.espacio.backend.identity.application.port.out.PasswordHasherPort;
import com.espacio.backend.identity.application.port.out.UserAccountRepositoryPort;
import com.espacio.backend.identity.application.service.IdentityApplicationService;
import com.espacio.backend.shared.application.port.out.DomainAuditLogPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class IdentityUseCaseConfig {

    @Bean
    public IdentityApplicationService identityApplicationService(
            UserAccountRepositoryPort userAccountRepositoryPort,
            PasswordHasherPort passwordHasherPort,
            LocalTokenIssuerPort localTokenIssuerPort,
            DomainAuditLogPort domainAuditLogPort
    ) {
        return new IdentityApplicationService(
                userAccountRepositoryPort,
                passwordHasherPort,
                localTokenIssuerPort,
                domainAuditLogPort
        );
    }
}
