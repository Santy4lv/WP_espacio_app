package com.espacio.backend.billing.infrastructure.adapter.out;

import com.espacio.backend.billing.application.port.out.WalletRepositoryPort;
import com.espacio.backend.billing.domain.WalletAccount;
import com.espacio.backend.billing.domain.WalletTransaction;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.stereotype.Repository;

@Repository
public class InMemoryWalletRepositoryAdapter implements WalletRepositoryPort {

    private final Map<String, WalletAccount> wallets = new ConcurrentHashMap<>();
    private final Map<String, List<WalletTransaction>> transactions = new ConcurrentHashMap<>();

    @Override
    public WalletAccount findOrCreateByTenantId(String tenantId) {
        return wallets.computeIfAbsent(tenantId, WalletAccount::empty);
    }

    @Override
    public WalletAccount save(WalletAccount account) {
        wallets.put(account.tenantId(), account);
        return account;
    }

    @Override
    public WalletTransaction appendTransaction(WalletTransaction transaction) {
        transactions.computeIfAbsent(transaction.tenantId(), key -> new CopyOnWriteArrayList<>())
                .add(transaction);
        return transaction;
    }

    @Override
    public List<WalletTransaction> findTransactionsByTenantId(String tenantId) {
        return transactions.getOrDefault(tenantId, List.of()).stream()
                .sorted(Comparator.comparing(WalletTransaction::createdAt).reversed())
                .toList();
    }
}
