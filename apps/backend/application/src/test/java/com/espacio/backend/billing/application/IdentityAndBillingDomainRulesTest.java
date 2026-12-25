package com.espacio.backend.billing.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.espacio.backend.billing.domain.EscrowAccount;
import com.espacio.backend.billing.domain.EscrowStatus;
import com.espacio.backend.billing.domain.PaymentMethodType;
import com.espacio.backend.billing.domain.WalletAccount;
import com.espacio.backend.catalog.domain.DomainInvariantException;
import com.espacio.backend.identity.domain.UserAccount;
import com.espacio.backend.identity.domain.UserRole;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class IdentityAndBillingDomainRulesTest {

    @Test
    void deunaFeeOnTopUpComputesExactTwoPercentInCents() {
        long depositCents = 1000L; // $10.00
        long feeCents = EscrowAccount.computeProcessingFeeCents(depositCents, EscrowAccount.DEFAULT_DEUNA_FEE_BPS);
        assertEquals(20L, feeCents); // $0.20

        EscrowAccount escrow = new EscrowAccount(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                "tenant-1",
                depositCents,
                feeCents,
                "USD",
                EscrowStatus.PENDING_PAYMENT,
                "DEUNA",
                PaymentMethodType.DEUNA_QR,
                "deuna_sim_123",
                "DEUNA|SIM",
                "https://deuna-sandbox.espacio.local/pay/123",
                "123456",
                Instant.now().plusSeconds(180),
                "simulated",
                "idem-1",
                Instant.now(),
                null,
                null
        );

        assertEquals(1020L, escrow.totalChargedCents()); // $10.20 total charged
        escrow.markHeld();
        assertEquals(EscrowStatus.HELD, escrow.status());
        escrow.returnToWallet();
        assertEquals(EscrowStatus.REFUNDED_TO_WALLET, escrow.status());
    }

    @Test
    void walletPreventsOverdraftAndSupportsZeroFeeReuse() {
        WalletAccount wallet = WalletAccount.empty("tenant-1");
        assertThrows(DomainInvariantException.class, () -> wallet.debit(500L));

        wallet.credit(1000L);
        wallet.debit(1000L);
        assertEquals(0L, wallet.balanceCents());

        wallet.credit(1000L);
        assertEquals(1000L, wallet.balanceCents());
    }

    @Test
    void selfRegistrationRejectsAdminRoleAndNormalizesUsername() {
        assertThrows(
                DomainInvariantException.class,
                () -> UserAccount.register(UUID.randomUUID(), "Boss", "$2a$10$hash", UserRole.ADMIN)
        );
        assertThrows(
                DomainInvariantException.class,
                () -> UserAccount.register(UUID.randomUUID(), "a", "$2a$10$hash", UserRole.TENANT)
        );

        UserAccount tenant = UserAccount.register(UUID.randomUUID(), "  Santi_EC ", "$2a$10$hash", UserRole.TENANT);
        assertEquals("santi_ec", tenant.username());
        assertEquals(UserRole.TENANT, tenant.role());
    }
}
