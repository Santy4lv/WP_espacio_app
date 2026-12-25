package com.espacio.backend.shared.security;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "espacio.security")
public record BackendSecurityProperties(boolean swaggerPublic, Cors cors, LocalJwt localJwt) {

    public BackendSecurityProperties {
        if (cors == null) {
            cors = new Cors(List.of(
                    "http://localhost:3000",
                    "http://localhost:4321",
                    "http://localhost:5000",
                    "http://localhost:5001",
                    "http://127.0.0.1:5000",
                    "http://127.0.0.1:5001",
                    "http://localhost:5173"
            ));
        }
        if (localJwt == null) {
            localJwt = new LocalJwt(false, "");
        }
    }

    public record Cors(List<String> allowedOrigins) {
        public Cors {
            if (allowedOrigins == null || allowedOrigins.isEmpty()) {
                allowedOrigins = List.of(
                        "http://localhost:3000",
                        "http://localhost:4321",
                        "http://localhost:5000",
                        "http://localhost:5001",
                        "http://127.0.0.1:5000",
                        "http://127.0.0.1:5001",
                        "http://localhost:5173"
                );
            }
        }
    }

    public record LocalJwt(boolean enabled, String secret) {}
}
