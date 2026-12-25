package com.espacio.backend.identity.infrastructure.persistence;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SpringDataUserAccountJpaRepository extends JpaRepository<UserAccountJpaEntity, String> {

    Optional<UserAccountJpaEntity> findByUsername(String username);

    boolean existsByUsername(String username);
}
