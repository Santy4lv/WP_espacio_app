package com.espacio.backend.shared.security;

import com.espacio.backend.identity.infrastructure.adapter.out.HmacJwtTokenIssuerAdapter;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@EnableConfigurationProperties(BackendSecurityProperties.class)
public class BackendSecurityConfig {

    private static final String[] SWAGGER_PATHS = {
        "/swagger-ui/**",
        "/swagger-ui.html",
        "/v3/api-docs",
        "/v3/api-docs/**"
    };

    @Bean
    public SecurityFilterChain backendSecurityFilterChain(
            HttpSecurity http,
            BackendSecurityProperties securityProperties
    ) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> {
                    auth.requestMatchers(HttpMethod.OPTIONS, "/**").permitAll();
                    auth.requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll();
                    auth.requestMatchers(HttpMethod.GET, "/api/v1/public/**").permitAll();
                    auth.requestMatchers(HttpMethod.POST, "/api/v1/auth/register", "/api/v1/auth/login").permitAll();
                    auth.requestMatchers(HttpMethod.POST, "/api/v1/webhooks/stripe", "/api/v1/webhooks/deuna").permitAll();

                    if (securityProperties.swaggerPublic()) {
                        auth.requestMatchers(SWAGGER_PATHS).permitAll();
                    } else {
                        auth.requestMatchers(SWAGGER_PATHS).hasRole("ADMIN");
                    }

                    // Evaluación Space-Fit (TENANT/LANDLORD/ADMIN) - must precede generic property POST rule
                    auth.requestMatchers(HttpMethod.POST, "/api/v1/properties/*/space-fit")
                            .hasAnyRole("TENANT", "LANDLORD", "ADMIN", "VISITOR", "OWNER");

                    // Gestión de inmuebles y franjas horarias (LANDLORD/ADMIN)
                    auth.requestMatchers(HttpMethod.POST, "/api/v1/properties/*/publish")
                            .hasAnyRole("LANDLORD", "ADMIN", "OWNER");
                    auth.requestMatchers(HttpMethod.POST, "/api/v1/properties/*/time-slots")
                            .hasAnyRole("LANDLORD", "ADMIN", "OWNER");
                    auth.requestMatchers(HttpMethod.POST, "/api/v1/properties/**")
                            .hasAnyRole("LANDLORD", "ADMIN", "OWNER");
                    auth.requestMatchers(HttpMethod.PUT, "/api/v1/properties/**")
                            .hasAnyRole("LANDLORD", "ADMIN", "OWNER");
                    auth.requestMatchers(HttpMethod.DELETE, "/api/v1/properties/**")
                            .hasAnyRole("LANDLORD", "ADMIN", "OWNER");

                    // Lectura pública de catálogo de propiedades (mutaciones siguen protegidas)
                    auth.requestMatchers(HttpMethod.GET, "/api/v1/properties", "/api/v1/properties/*").permitAll();
                    auth.requestMatchers(HttpMethod.GET, "/api/v1/properties/**").authenticated();

                    // Gestión de visitas/reservas (TENANT/LANDLORD/ADMIN)
                    auth.requestMatchers(HttpMethod.POST, "/api/v1/time-slots/*/visit-requests")
                            .hasAnyRole("TENANT", "LANDLORD", "ADMIN", "VISITOR", "OWNER");
                    auth.requestMatchers(HttpMethod.GET, "/api/v1/visits/**")
                            .hasAnyRole("TENANT", "LANDLORD", "ADMIN", "VISITOR", "OWNER");
                    auth.requestMatchers(HttpMethod.POST, "/api/v1/visits/**")
                            .hasAnyRole("TENANT", "LANDLORD", "ADMIN", "VISITOR", "OWNER");
                    auth.requestMatchers(HttpMethod.PATCH, "/api/v1/visits/**")
                            .hasAnyRole("TENANT", "LANDLORD", "ADMIN", "VISITOR", "OWNER");
                    auth.requestMatchers(HttpMethod.DELETE, "/api/v1/visits/**")
                            .hasAnyRole("TENANT", "LANDLORD", "ADMIN", "VISITOR", "OWNER");

                    // Facturación / Escrow / ESPACIO Wallet (autenticado)
                    auth.requestMatchers("/api/v1/billing/**")
                            .hasAnyRole("TENANT", "LANDLORD", "ADMIN", "VISITOR", "OWNER");

                    // Compat legacy paths (normalized to 3-role model + aliases)
                    auth.requestMatchers("/api/v1/admin/**").hasRole("ADMIN");
                    auth.requestMatchers("/api/v1/owner/**").hasAnyRole("LANDLORD", "ADMIN", "OWNER");

                    auth.requestMatchers("/api/v1/**").authenticated();
                    auth.anyRequest().authenticated();
                })
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(keycloakJwtAuthenticationConverter()))
                );

        if (!securityProperties.swaggerPublic()) {
            http.httpBasic(Customizer.withDefaults());
        }

        return http.build();
    }

    @Bean
    public JwtDecoder jwtDecoder(
            BackendSecurityProperties securityProperties,
            @Value("${spring.security.oauth2.resourceserver.jwt.jwk-set-uri}") String jwkSetUri
    ) {
        JwtDecoder keycloakDecoder = NimbusJwtDecoder.withJwkSetUri(jwkSetUri).build();
        if (securityProperties.localJwt() == null || !securityProperties.localJwt().enabled()) {
            return keycloakDecoder;
        }
        String secret = HmacJwtTokenIssuerAdapter.resolveSigningSecret(securityProperties);
        SecretKeySpec secretKey = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        JwtDecoder localHmacDecoder = NimbusJwtDecoder.withSecretKey(secretKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        return token -> isHs256Jwt(token)
                ? localHmacDecoder.decode(token)
                : keycloakDecoder.decode(token);
    }

    private static boolean isHs256Jwt(String token) {
        if (token == null) {
            return false;
        }
        int dot = token.indexOf('.');
        if (dot <= 0) {
            return false;
        }
        try {
            String headerJson = new String(
                    Base64.getUrlDecoder().decode(token.substring(0, dot)),
                    StandardCharsets.UTF_8
            );
            return headerJson.contains("\"HS256\"");
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(BackendSecurityProperties securityProperties) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(securityProperties.cors().allowedOrigins());
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of(
                "Authorization",
                "Content-Type",
                "Accept",
                "X-User-Id",
                "X-Tenant-ID",
                "X-Correlation-ID",
                "Idempotency-Key"
        ));
        configuration.setExposedHeaders(List.of("X-Correlation-ID"));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    static Converter<Jwt, AbstractAuthenticationToken> keycloakJwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(BackendSecurityConfig::extractAuthorities);
        return converter;
    }

    static Collection<GrantedAuthority> extractAuthorities(Jwt jwt) {
        JwtGrantedAuthoritiesConverter scopeConverter = new JwtGrantedAuthoritiesConverter();
        Set<GrantedAuthority> authorities = new HashSet<>(scopeConverter.convert(jwt));

        addRoleAuthorities(authorities, jwt.getClaimAsStringList("roles"));
        Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
        if (realmAccess != null && realmAccess.get("roles") instanceof Collection<?> realmRoles) {
            for (Object role : realmRoles) {
                if (role != null) {
                    addNormalizedRole(authorities, role.toString());
                }
            }
        }
        return authorities;
    }

    private static void addRoleAuthorities(Set<GrantedAuthority> authorities, Collection<String> roles) {
        if (roles == null) {
            return;
        }
        for (String role : roles) {
            addNormalizedRole(authorities, role);
        }
    }

    private static void addNormalizedRole(Set<GrantedAuthority> authorities, String role) {
        if (role == null || role.isBlank()) {
            return;
        }
        String normalized = normalizeRole(role.trim().toUpperCase());
        authorities.add(new SimpleGrantedAuthority("ROLE_" + normalized));
    }

    /**
     * Canonical roles: LANDLORD, TENANT, ADMIN.
     * Backward-compat aliases: OWNER -> LANDLORD, VISITOR -> TENANT.
     */
    static String normalizeRole(String roleUpperCase) {
        return switch (roleUpperCase) {
            case "OWNER" -> "LANDLORD";
            case "VISITOR" -> "TENANT";
            default -> roleUpperCase;
        };
    }
}
