package com.espacio.backend.billing.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "espacio.billing")
public record BillingProperties(
        String provider,
        int feeBps,
        Deuna deuna
) {
    public BillingProperties {
        if (provider == null || provider.isBlank()) {
            provider = "deuna";
        }
        if (feeBps <= 0) {
            feeBps = 200; // 2.00% Deuna Empresas reference fee charged on top-up
        }
        if (deuna == null) {
            deuna = new Deuna("", "", "", "", "");
        }
    }

    public record Deuna(
            String apiBaseUrl,
            String apiKey,
            String apiSecret,
            String webhookSecret,
            String pointOfSale
    ) {
        public boolean isLiveConfigured() {
            return apiBaseUrl != null && !apiBaseUrl.isBlank()
                    && apiKey != null && !apiKey.isBlank();
        }
    }
}
