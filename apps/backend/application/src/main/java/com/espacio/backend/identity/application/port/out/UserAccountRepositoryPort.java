package com.espacio.backend.identity.application.port.out;

import com.espacio.backend.identity.domain.UserAccount;
import java.util.Optional;
import java.util.UUID;

public interface UserAccountRepositoryPort {

    Optional<UserAccount> findByUsername(String normalizedUsername);

    Optional<UserAccount> findById(UUID userId);

    boolean existsByUsername(String normalizedUsername);

    UserAccount save(UserAccount account);
}
