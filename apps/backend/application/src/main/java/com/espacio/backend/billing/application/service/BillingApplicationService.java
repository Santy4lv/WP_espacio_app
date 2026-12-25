package com.espacio.backend.billing.application.service;

import com.espacio.backend.billing.application.port.in.CreateEscrowIntentUseCase;
import com.espacio.backend.billing.application.port.in.GetEscrowStatusUseCase;
import com.espacio.backend.billing.application.port.in.HandlePaymentWebhookUseCase;
import com.espacio.backend.billing.application.port.in.SettleEscrowUseCase;
import com.espacio.backend.billing.application.port.in.WalletUseCase;
import com.espacio.backend.billing.application.port.out.EscrowRepositoryPort;
import com.espacio.backend.billing.application.port.out.PaymentGatewayPort;
import com.espacio.backend.billing.application.port.out.WalletRepositoryPort;
import com.espacio.backend.billing.domain.EscrowAccount;
import com.espacio.backend.billing.domain.EscrowStatus;
import com.espacio.backend.billing.domain.PaymentMethodType;
import com.espacio.backend.billing.domain.WalletAccount;
import com.espacio.backend.billing.domain.WalletTransaction;
import com.espacio.backend.catalog.domain.DomainInvariantException;
import com.espacio.backend.scheduling.application.port.in.CheckInVisitUseCase;
import com.espacio.backend.scheduling.application.port.out.VisitRequestRepositoryPort;
import com.espacio.backend.scheduling.domain.VisitRequest;
import com.espacio.backend.shared.application.port.out.DomainAuditLogPort;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public final class BillingApplicationService implements
        CreateEscrowIntentUseCase,
        HandlePaymentWebhookUseCase,
        GetEscrowStatusUseCase,
        SettleEscrowUseCase,
        WalletUseCase {

    private final EscrowRepositoryPort escrowRepositoryPort;
    private final WalletRepositoryPort walletRepositoryPort;
    private final PaymentGatewayPort paymentGatewayPort;
    private final VisitRequestRepositoryPort visitRequestRepositoryPort;
    private final CheckInVisitUseCase checkInVisitUseCase;
    private final DomainAuditLogPort domainAuditLogPort;

    public BillingApplicationService(
            EscrowRepositoryPort escrowRepositoryPort,
            WalletRepositoryPort walletRepositoryPort,
            PaymentGatewayPort paymentGatewayPort,
            VisitRequestRepositoryPort visitRequestRepositoryPort,
            CheckInVisitUseCase checkInVisitUseCase,
            DomainAuditLogPort domainAuditLogPort
    ) {
        this.escrowRepositoryPort = Objects.requireNonNull(escrowRepositoryPort, "escrowRepositoryPort is required");
        this.walletRepositoryPort = Objects.requireNonNull(walletRepositoryPort, "walletRepositoryPort is required");
        this.paymentGatewayPort = Objects.requireNonNull(paymentGatewayPort, "paymentGatewayPort is required");
        this.visitRequestRepositoryPort = Objects.requireNonNull(
                visitRequestRepositoryPort, "visitRequestRepositoryPort is required");
        this.checkInVisitUseCase = Objects.requireNonNull(checkInVisitUseCase, "checkInVisitUseCase is required");
        this.domainAuditLogPort = domainAuditLogPort;
    }

    @Override
    public EscrowAccount createEscrowIntent(CreateEscrowCommand command) {
        Objects.requireNonNull(command, "command is required");
        String idempotencyKey = (command.idempotencyKey() == null || command.idempotencyKey().isBlank())
                ? "visit-" + command.visitId() + "-" + command.paymentMethod()
                : command.idempotencyKey().trim();

        Optional<EscrowAccount> existingByKey = escrowRepositoryPort.findByIdempotencyKey(idempotencyKey);
        if (existingByKey.isPresent()) {
            return existingByKey.get();
        }
        Optional<EscrowAccount> existingByVisit = escrowRepositoryPort.findByVisitId(command.visitId());
        if (existingByVisit.isPresent() && existingByVisit.get().status() != EscrowStatus.VOIDED) {
            return existingByVisit.get();
        }

        VisitRequest visit = visitRequestRepositoryPort.findById(command.visitId())
                .filter(v -> !v.isDeleted())
                .orElseThrow(() -> new DomainInvariantException(
                        "VISIT_NOT_FOUND",
                        "VisitRequest not found: " + command.visitId()
                ));

        PaymentMethodType method = command.paymentMethod() == null
                ? PaymentMethodType.DEUNA_QR
                : command.paymentMethod();
        String currency = (command.currency() == null || command.currency().isBlank())
                ? "USD"
                : command.currency().toUpperCase();
        String tenantId = (command.tenantId() == null || command.tenantId().isBlank())
                ? visit.tenantId()
                : command.tenantId().trim();

        if (method == PaymentMethodType.ESPACIO_WALLET) {
            WalletAccount wallet = walletRepositoryPort.findOrCreateByTenantId(tenantId);
            wallet.debit(command.depositAmountCents());
            walletRepositoryPort.save(wallet);

            UUID escrowId = UUID.randomUUID();
            String reference = "wal_" + escrowId.toString().replace("-", "").substring(0, 16);
            EscrowAccount escrow = new EscrowAccount(
                    escrowId,
                    visit.visitId(),
                    visit.propertyId(),
                    tenantId,
                    command.depositAmountCents(),
                    0L,
                    currency,
                    EscrowStatus.HELD,
                    "ESPACIO_WALLET",
                    PaymentMethodType.ESPACIO_WALLET,
                    reference,
                    null,
                    null,
                    null,
                    null,
                    "internal-wallet",
                    idempotencyKey,
                    Instant.now(),
                    Instant.now(),
                    null
            );
            EscrowAccount saved = escrowRepositoryPort.save(escrow);
            walletRepositoryPort.appendTransaction(new WalletTransaction(
                    UUID.randomUUID(),
                    tenantId,
                    WalletTransaction.TransactionType.ESCROW_LOCK,
                    -command.depositAmountCents(),
                    0L,
                    saved.escrowAccountId().toString(),
                    "Garantía reservada desde saldo ESPACIO Wallet ($0.00 tarifa)",
                    Instant.now()
            ));
            checkInVisitUseCase.confirmVisitAndIssueQr(visit.visitId(), tenantId);
            recordAudit(saved.escrowAccountId().toString(), "ESCROW_LOCKED_FROM_WALLET", tenantId, Map.of(
                    "visitId", visit.visitId().toString(),
                    "depositAmountCents", saved.depositAmountCents(),
                    "processingFeeCents", 0L
            ));
            return saved;
        }

        // External rail (Deuna): processing fee (2%) is added on top-up so credited deposit stays intact.
        long processingFeeCents = EscrowAccount.computeProcessingFeeCents(
                command.depositAmountCents(),
                paymentGatewayPort.processingFeeBps()
        );
        long totalChargeCents = command.depositAmountCents() + processingFeeCents;
        UUID escrowId = UUID.randomUUID();

        PaymentGatewayPort.PaymentRequestResult gatewayResult = paymentGatewayPort.createPaymentRequest(
                new PaymentGatewayPort.PaymentRequestCommand(
                        escrowId,
                        visit.visitId(),
                        tenantId,
                        totalChargeCents,
                        currency,
                        method,
                        "Garantía de visita ESPACIO (" + visit.visitId().toString().substring(0, 8) + ")",
                        idempotencyKey
                )
        );

        EscrowAccount escrow = new EscrowAccount(
                escrowId,
                visit.visitId(),
                visit.propertyId(),
                tenantId,
                command.depositAmountCents(),
                processingFeeCents,
                currency,
                EscrowStatus.PENDING_PAYMENT,
                gatewayResult.provider(),
                method,
                gatewayResult.paymentReference(),
                gatewayResult.qrPayload(),
                gatewayResult.paymentLink(),
                gatewayResult.uniqueCode(),
                gatewayResult.codeExpiresAt(),
                gatewayResult.mode(),
                idempotencyKey,
                Instant.now(),
                null,
                null
        );
        EscrowAccount saved = escrowRepositoryPort.save(escrow);
        recordAudit(saved.escrowAccountId().toString(), "ESCROW_INTENT_CREATED", tenantId, Map.of(
                "provider", saved.provider(),
                "mode", saved.mode(),
                "depositAmountCents", saved.depositAmountCents(),
                "processingFeeCents", saved.processingFeeCents(),
                "totalChargedCents", saved.totalChargedCents()
        ));
        return saved;
    }

    @Override
    public EscrowAccount handleWebhook(PaymentWebhookEvent event) {
        Objects.requireNonNull(event, "event is required");
        if (!paymentGatewayPort.verifyWebhookSignature(event.rawPayload(), event.signatureHeader())) {
            throw new DomainInvariantException("WEBHOOK_SIGNATURE_INVALID", "Invalid payment webhook signature");
        }
        EscrowAccount escrow = escrowRepositoryPort.findByPaymentReference(event.paymentReference())
                .orElseThrow(() -> new DomainInvariantException(
                        "ESCROW_NOT_FOUND",
                        "No escrow found for payment reference: " + event.paymentReference()
                ));

        String normalizedStatus = event.status() == null ? "" : event.status().trim().toUpperCase();
        if ("SUCCEEDED".equals(normalizedStatus)
                || "PAID".equals(normalizedStatus)
                || "PAYMENT_INTENT.SUCCEEDED".equals(normalizedStatus)
                || "APPROVED".equals(normalizedStatus)) {
            return markHeldAndConfirmVisit(escrow, "payment-webhook");
        }
        if ("FAILED".equals(normalizedStatus) || "EXPIRED".equals(normalizedStatus)) {
            if (escrow.status() == EscrowStatus.PENDING_PAYMENT) {
                escrow.voidPending();
                escrowRepositoryPort.save(escrow);
            }
        }
        return escrow;
    }

    @Override
    public EscrowAccount simulateConfirm(UUID escrowAccountId, String actorId) {
        EscrowAccount escrow = loadOrThrow(escrowAccountId);
        if (!"simulated".equalsIgnoreCase(escrow.mode())) {
            throw new DomainInvariantException(
                    "SIMULATION_NOT_ALLOWED",
                    "simulateConfirm is only available in simulated payment mode"
            );
        }
        return markHeldAndConfirmVisit(escrow, actorId);
    }

    @Override
    public SettlementResult returnToWallet(UUID escrowAccountId, String actorId, String reason) {
        EscrowAccount escrow = loadOrThrow(escrowAccountId);
        return executeReturnToWallet(escrow, actorId, reason);
    }

    @Override
    public SettlementResult returnVisitEscrowToWallet(UUID visitId, String actorId, String reason) {
        Optional<EscrowAccount> maybeEscrow = escrowRepositoryPort.findByVisitId(visitId);
        if (maybeEscrow.isEmpty()) {
            WalletAccount current = walletRepositoryPort.findOrCreateByTenantId(actorId);
            return new SettlementResult(null, current, 0L, "Sin depósito de garantía asociado a esta visita.");
        }
        EscrowAccount escrow = maybeEscrow.get();
        if (escrow.status() == EscrowStatus.REFUNDED_TO_WALLET) {
            WalletAccount current = walletRepositoryPort.findOrCreateByTenantId(escrow.tenantId());
            return new SettlementResult(escrow, current, 0L, "El depósito ya fue devuelto al saldo ESPACIO Wallet.");
        }
        if (escrow.status() != EscrowStatus.HELD) {
            WalletAccount current = walletRepositoryPort.findOrCreateByTenantId(escrow.tenantId());
            return new SettlementResult(
                    escrow,
                    current,
                    0L,
                    "Escrow en estado " + escrow.status() + " (no requiere devolución)."
            );
        }
        return executeReturnToWallet(escrow, actorId, reason);
    }

    @Override
    public SettlementResult refundToBank(UUID escrowAccountId, String actorId) {
        EscrowAccount escrow = loadOrThrow(escrowAccountId);
        if (escrow.status() == EscrowStatus.REFUNDED_100) {
            WalletAccount wallet = walletRepositoryPort.findOrCreateByTenantId(escrow.tenantId());
            return new SettlementResult(escrow, wallet, 0L, "Reembolso bancario ya registrado.");
        }
        escrow.refundToBank();
        EscrowAccount saved = escrowRepositoryPort.save(escrow);
        walletRepositoryPort.appendTransaction(new WalletTransaction(
                UUID.randomUUID(),
                saved.tenantId(),
                WalletTransaction.TransactionType.BANK_REFUND,
                saved.depositAmountCents(),
                0L,
                saved.escrowAccountId().toString(),
                "Solicitud de reembolso bancario registrada (" + saved.provider() + ")",
                Instant.now()
        ));
        recordAudit(saved.escrowAccountId().toString(), "ESCROW_REFUNDED_TO_BANK", actorId, Map.of(
                "depositAmountCents", saved.depositAmountCents(),
                "provider", saved.provider()
        ));
        WalletAccount wallet = walletRepositoryPort.findOrCreateByTenantId(saved.tenantId());
        String note = "simulated".equalsIgnoreCase(saved.mode())
                ? "Reembolso simulado del 100% del depósito ($0.00 tarifa interna)."
                : "Deuna realiza cobro inmediato: devolución bancaria agendada manualmente.";
        return new SettlementResult(saved, wallet, 0L, note);
    }

    @Override
    public EscrowAccount getEscrow(UUID escrowAccountId) {
        return loadOrThrow(escrowAccountId);
    }

    @Override
    public Optional<EscrowAccount> findByVisitId(UUID visitId) {
        return escrowRepositoryPort.findByVisitId(visitId);
    }

    @Override
    public WalletSnapshot getWalletSnapshot(String tenantId) {
        WalletAccount account = walletRepositoryPort.findOrCreateByTenantId(tenantId);
        return new WalletSnapshot(account, walletRepositoryPort.findTransactionsByTenantId(tenantId));
    }

    private EscrowAccount markHeldAndConfirmVisit(EscrowAccount escrow, String actorId) {
        boolean wasPending = escrow.status() == EscrowStatus.PENDING_PAYMENT;
        escrow.markHeld();
        EscrowAccount saved = escrowRepositoryPort.save(escrow);

        if (wasPending) {
            walletRepositoryPort.appendTransaction(new WalletTransaction(
                    UUID.randomUUID(),
                    saved.tenantId(),
                    WalletTransaction.TransactionType.TOP_UP_DEUNA,
                    saved.depositAmountCents(),
                    saved.processingFeeCents(),
                    saved.paymentReference(),
                    "Recarga " + saved.provider() + " acreditada como garantía (tarifa 2% cobrada al recargar)",
                    Instant.now()
            ));
            checkInVisitUseCase.confirmVisitAndIssueQr(saved.visitId(), actorId);
            recordAudit(saved.escrowAccountId().toString(), "ESCROW_PAYMENT_HELD", actorId, Map.of(
                    "visitId", saved.visitId().toString(),
                    "paymentReference", saved.paymentReference(),
                    "depositAmountCents", saved.depositAmountCents(),
                    "processingFeeCents", saved.processingFeeCents()
            ));
        }
        return saved;
    }

    private SettlementResult executeReturnToWallet(EscrowAccount escrow, String actorId, String reason) {
        boolean wasHeld = escrow.status() == EscrowStatus.HELD;
        escrow.returnToWallet();
        EscrowAccount saved = escrowRepositoryPort.save(escrow);
        WalletAccount wallet = walletRepositoryPort.findOrCreateByTenantId(saved.tenantId());
        long returned = 0L;
        if (wasHeld) {
            returned = saved.depositAmountCents();
            wallet.credit(returned);
            walletRepositoryPort.save(wallet);
            walletRepositoryPort.appendTransaction(new WalletTransaction(
                    UUID.randomUUID(),
                    saved.tenantId(),
                    WalletTransaction.TransactionType.ESCROW_RETURN,
                    returned,
                    0L,
                    saved.escrowAccountId().toString(),
                    (reason == null || reason.isBlank())
                            ? "Garantía devuelta a ESPACIO Wallet tras Check-In QR ($0.00 tarifa)"
                            : reason,
                    Instant.now()
            ));
            recordAudit(saved.escrowAccountId().toString(), "ESCROW_RETURNED_TO_WALLET", actorId, Map.of(
                    "visitId", saved.visitId().toString(),
                    "returnedCents", returned
            ));
        }
        return new SettlementResult(
                saved,
                wallet,
                returned,
                "Depósito devuelto al saldo ESPACIO Wallet sin comisión ($0.00) para reutilizar en futuras visitas."
        );
    }

    private EscrowAccount loadOrThrow(UUID escrowAccountId) {
        return escrowRepositoryPort.findById(escrowAccountId)
                .orElseThrow(() -> new DomainInvariantException(
                        "ESCROW_NOT_FOUND",
                        "EscrowAccount not found: " + escrowAccountId
                ));
    }

    private void recordAudit(String aggregateId, String eventType, String actorId, Map<String, Object> metadata) {
        if (domainAuditLogPort != null) {
            domainAuditLogPort.append("EscrowAccount", aggregateId, eventType, actorId, metadata);
        }
    }
}
