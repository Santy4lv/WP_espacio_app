package com.espacio.gateway.config;

import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GatewayRouteConfig {

    @Bean
    public RouteLocator espacioRoutes(RouteLocatorBuilder builder, GatewayRoutesProperties routes) {
        return builder.routes()
                .route("catalog-service", r -> r
                        .path("/api/v1/properties/**", "/api/v1/public/**", "/api/v1/auth/**", "/api/v1/rag/**")
                        .uri(routes.catalogUri()))
                .route("scheduling-service", r -> r
                        .path("/api/v1/time-slots/**", "/api/v1/visit-requests/**", "/api/v1/visits/**")
                        .uri(routes.schedulingUri()))
                .route("payment-service", r -> r
                        .path("/api/v1/payments/**", "/api/v1/billing/**", "/api/v1/webhooks/stripe", "/api/v1/webhooks/deuna", "/api/v1/invoices/**")
                        .uri(routes.paymentUri()))
                .build();
    }
}
