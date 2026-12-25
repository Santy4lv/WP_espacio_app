package com.espacio.backend.billing.application.port.out;

import com.espacio.backend.billing.domain.WalletAccount;
import com.espacio.backend.billing.domain.WalletTransaction;
import java.util.List;

public interface WalletRepositoryPort {

    WalletAccount findOrCreateByTenantId(String tenantId);

    WalletAccount save(WalletAccount account);

    WalletTransaction appendTransaction(WalletTransaction transaction);

    List<WalletTransaction> findTransactionsByTenantId(String tenantId);
}
