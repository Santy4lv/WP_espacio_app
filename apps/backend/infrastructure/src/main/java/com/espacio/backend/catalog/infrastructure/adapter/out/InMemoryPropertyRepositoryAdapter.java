package com.espacio.backend.catalog.infrastructure.adapter.out;

import com.espacio.backend.catalog.application.port.out.PropertyRepositoryPort;
import com.espacio.backend.catalog.domain.AccessSpecification;
import com.espacio.backend.catalog.domain.Property;
import com.espacio.backend.catalog.domain.PropertyStatus;
import com.espacio.backend.catalog.domain.RoomDimension;
import com.espacio.backend.shared.domain.AuditMetadata;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Repository;

/**
 * Outbound Property repository adapter.
 * Physical DELETE is prohibited; soft-deleted records remain in storage with DELETED status and deletedAt timestamp.
 */
@Repository
public class InMemoryPropertyRepositoryAdapter implements PropertyRepositoryPort {

    private final Map<UUID, Property> store = new ConcurrentHashMap<>();

    public InMemoryPropertyRepositoryAdapter() {
        UUID demoId1 = UUID.fromString("11111111-1111-4111-8111-111111111111");
        store.put(demoId1, new Property(
                demoId1,
                "landlord-demo-01",
                "Local Comercial La Carolina 120m2",
                "La Carolina, Quito",
                "COMMERCIAL_RETAIL",
                145_000L,
                List.of(new RoomDimension("Main Hall", 12.0, 10.0, 3.2)),
                new AccessSpecification(1.4, 2.3, 0, true),
                PropertyStatus.AVAILABLE,
                AuditMetadata.create("landlord-demo-01")
        ));
        UUID demoId2 = UUID.fromString("22222222-2222-4222-8222-222222222222");
        store.put(demoId2, new Property(
                demoId2,
                "landlord-demo-02",
                "Estudio Creativo Cumbaya 85m2",
                "Cumbaya, Quito",
                "WAREHOUSE_STUDIO",
                185_000L,
                List.of(new RoomDimension("Studio Floor", 10.0, 8.5, 3.5)),
                new AccessSpecification(1.6, 2.4, 1, true),
                PropertyStatus.AVAILABLE,
                AuditMetadata.create("landlord-demo-02")
        ));
    }

    @Override
    public Optional<Property> findById(UUID propertyId) {
        return Optional.ofNullable(store.get(propertyId))
                .filter(p -> !p.isDeleted());
    }

    @Override
    public List<Property> findAllActive() {
        return store.values().stream()
                .filter(p -> !p.isDeleted())
                .toList();
    }

    @Override
    public Optional<Property> findByPublicCode(String publicCode) {
        if (publicCode == null || publicCode.isBlank()) {
            return Optional.empty();
        }
        String normalized = publicCode.trim();
        try {
            UUID asUuid = UUID.fromString(normalized);
            return Optional.ofNullable(store.get(asUuid));
        } catch (IllegalArgumentException ignored) {
            // Not a UUID; resolve by deterministic public code.
        }
        String normalizedUpper = normalized.toUpperCase();
        return store.values().stream()
                .filter(p -> p.publicCode().equalsIgnoreCase(normalizedUpper)
                        || p.propertyId().toString().equalsIgnoreCase(normalized))
                .findFirst();
    }

    @Override
    public Property save(Property property) {
        store.put(property.propertyId(), property);
        return property;
    }
}
