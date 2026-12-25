package com.espacio.backend.billing.infrastructure.config;

import com.espacio.backend.billing.application.port.out.EscrowRepositoryPort;
import com.espacio.backend.billing.application.port.out.PaymentGatewayPort;
import com.espacio.backend.billing.application.port.out.WalletRepositoryPort;
import com.espacio.backend.billing.application.service.BillingApplicationService;
import com.espacio.backend.billing.infrastructure.adapter.out.DeunaMerchantApiAdapter;
import com.espacio.backend.billing.infrastructure.adapter.out.SimulatedDeunaGatewayAdapter;
import com.espacio.backend.scheduling.application.port.in.CheckInVisitUseCase;
import com.espacio.backend.scheduling.application.port.out.VisitRequestRepositoryPort;
import com.espacio.backend.shared.application.port.out.DomainAuditLogPort;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(BillingProperties.class)
public class BillingUseCaseConfig {

    @Bean
    public PaymentGatewayPort paymentGatewayPort(BillingProperties properties) {
        if (properties.deuna() != null && properties.deuna().isLiveConfigured()) {
            return new DeunaMerchantApiAdapter(properties.deuna(), properties.feeBps());
        }
        return new SimulatedDeunaGatewayAdapter(properties.feeBps());
    }

    @Bean
    public BillingApplicationService billingApplicationService(
            EscrowRepositoryPort escrowRepositoryPort,
            WalletRepositoryPort walletRepositoryPort,
            PaymentGatewayPort paymentGatewayPort,
            VisitRequestRepositoryPort visitRequestRepositoryPort,
            CheckInVisitUseCase checkInVisitUseCase,
            DomainAuditLogPort domainAuditLogPort
    ) {
        return new BillingApplicationService(
                escrowRepositoryPort,
                walletRepositoryPort,
                paymentGatewayPort,
                visitRequestRepositoryPort,
                checkInVisitUseCase,
                domainAuditLogPort
        );
    }
}
