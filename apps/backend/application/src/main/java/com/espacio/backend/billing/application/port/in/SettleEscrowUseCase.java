package com.espacio.backend.billing.application.port.in;

import com.espacio.backend.billing.domain.EscrowAccount;
import com.espacio.backend.billing.domain.WalletAccount;
import java.util.UUID;

public interface SettleEscrowUseCase {

    record SettlementResult(
            EscrowAccount escrow,
            WalletAccount wallet,
            long returnedToWalletCents,
            String settlementNote
    ) {}

    EscrowAccount simulateConfirm(UUID escrowAccountId, String actorId);

    SettlementResult returnToWallet(UUID escrowAccountId, String actorId, String reason);

    SettlementResult returnVisitEscrowToWallet(UUID visitId, String actorId, String reason);

    SettlementResult refundToBank(UUID escrowAccountId, String actorId);
}
