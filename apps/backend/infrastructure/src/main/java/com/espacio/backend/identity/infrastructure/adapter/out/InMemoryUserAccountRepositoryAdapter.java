package com.espacio.backend.identity.infrastructure.adapter.out;

import com.espacio.backend.identity.application.port.out.UserAccountRepositoryPort;
import com.espacio.backend.identity.domain.UserAccount;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Repository;

@Repository
public class InMemoryUserAccountRepositoryAdapter implements UserAccountRepositoryPort {

    private final Map<UUID, UserAccount> byId = new ConcurrentHashMap<>();
    private final Map<String, UUID> idByUsername = new ConcurrentHashMap<>();

    @Override
    public Optional<UserAccount> findByUsername(String normalizedUsername) {
        if (normalizedUsername == null) {
            return Optional.empty();
        }
        UUID id = idByUsername.get(normalizedUsername);
        return id == null ? Optional.empty() : Optional.ofNullable(byId.get(id));
    }

    @Override
    public Optional<UserAccount> findById(UUID userId) {
        return Optional.ofNullable(byId.get(userId));
    }

    @Override
    public boolean existsByUsername(String normalizedUsername) {
        return normalizedUsername != null && idByUsername.containsKey(normalizedUsername);
    }

    @Override
    public UserAccount save(UserAccount account) {
        byId.put(account.userId(), account);
        idByUsername.put(account.username(), account.userId());
        return account;
    }
}
