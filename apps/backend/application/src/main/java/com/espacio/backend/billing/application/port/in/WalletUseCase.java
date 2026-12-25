package com.espacio.backend.billing.application.port.in;

import com.espacio.backend.billing.domain.WalletAccount;
import com.espacio.backend.billing.domain.WalletTransaction;
import java.util.List;

public interface WalletUseCase {

    record WalletSnapshot(WalletAccount account, List<WalletTransaction> transactions) {}

    WalletSnapshot getWalletSnapshot(String tenantId);
}
