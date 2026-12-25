package com.espacio.backend.identity.infrastructure.adapter.out;

import com.espacio.backend.identity.application.port.out.UserAccountRepositoryPort;
import com.espacio.backend.identity.domain.UserAccount;
import com.espacio.backend.identity.domain.UserRole;
import com.espacio.backend.identity.infrastructure.persistence.SpringDataUserAccountJpaRepository;
import com.espacio.backend.identity.infrastructure.persistence.UserAccountJpaEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Repository;

@Repository
@Primary
@ConditionalOnProperty(name = "spring.datasource.url")
public class MySqlUserAccountRepositoryAdapter implements UserAccountRepositoryPort {

    private final SpringDataUserAccountJpaRepository jpaRepository;

    public MySqlUserAccountRepositoryAdapter(SpringDataUserAccountJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public Optional<UserAccount> findByUsername(String normalizedUsername) {
        return jpaRepository.findByUsername(normalizedUsername).map(this::toDomain);
    }

    @Override
    public Optional<UserAccount> findById(UUID userId) {
        return jpaRepository.findById(userId.toString()).map(this::toDomain);
    }

    @Override
    public boolean existsByUsername(String normalizedUsername) {
        return jpaRepository.existsByUsername(normalizedUsername);
    }

    @Override
    public UserAccount save(UserAccount account) {
        UserAccountJpaEntity entity = new UserAccountJpaEntity();
        entity.setUserId(account.userId().toString());
        entity.setUsername(account.username());
        entity.setPasswordHash(account.passwordHash());
        entity.setRole(account.role().name());
        entity.setCreatedAt(account.createdAt());
        entity.setUpdatedAt(account.updatedAt());
        return toDomain(jpaRepository.save(entity));
    }

    private UserAccount toDomain(UserAccountJpaEntity entity) {
        return new UserAccount(
                UUID.fromString(entity.getUserId()),
                entity.getUsername(),
                entity.getPasswordHash(),
                UserRole.valueOf(entity.getRole()),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}
