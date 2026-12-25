package com.espacio.backend.billing.infrastructure.adapter.in.web;

import com.espacio.backend.billing.application.port.in.CreateEscrowIntentUseCase;
import com.espacio.backend.billing.application.port.in.GetEscrowStatusUseCase;
import com.espacio.backend.billing.application.port.in.SettleEscrowUseCase;
import com.espacio.backend.billing.application.port.in.WalletUseCase;
import com.espacio.backend.billing.domain.EscrowAccount;
import com.espacio.backend.billing.domain.PaymentMethodType;
import com.espacio.backend.billing.domain.WalletTransaction;
import com.espacio.backend.shared.security.AuthenticatedUserResolver;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Provider-agnostic billing endpoints supporting Deuna (Banco Pichincha) escrow deposits
 * with 2% top-up fee and $0-fee reusable ESPACIO Wallet credits.
 */
@RestController
@RequestMapping("/api/v1/billing")
public class BillingController {

    private final CreateEscrowIntentUseCase createEscrowIntentUseCase;
    private final GetEscrowStatusUseCase getEscrowStatusUseCase;
    private final SettleEscrowUseCase settleEscrowUseCase;
    private final WalletUseCase walletUseCase;

    public BillingController(
            CreateEscrowIntentUseCase createEscrowIntentUseCase,
            GetEscrowStatusUseCase getEscrowStatusUseCase,
            SettleEscrowUseCase settleEscrowUseCase,
            WalletUseCase walletUseCase
    ) {
        this.createEscrowIntentUseCase = createEscrowIntentUseCase;
        this.getEscrowStatusUseCase = getEscrowStatusUseCase;
        this.settleEscrowUseCase = settleEscrowUseCase;
        this.walletUseCase = walletUseCase;
    }

    @PostMapping("/escrow/intent")
    public ResponseEntity<EscrowResponse> createEscrowIntent(
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateEscrowRequest request
    ) {
        String actorId = AuthenticatedUserResolver.resolveActorId(headerUserId, request.tenantId());
        EscrowAccount escrow = createEscrowIntentUseCase.createEscrowIntent(
                new CreateEscrowIntentUseCase.CreateEscrowCommand(
                        request.visitId(),
                        actorId,
                        request.depositAmountCents(),
                        request.currency() == null ? "USD" : request.currency(),
                        request.paymentMethod() == null ? PaymentMethodType.DEUNA_QR : request.paymentMethod(),
                        idempotencyKey
                )
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(EscrowResponse.from(escrow));
    }

    @GetMapping("/escrow/by-visit/{visitId}")
    public ResponseEntity<EscrowResponse> getByVisit(@PathVariable UUID visitId) {
        return getEscrowStatusUseCase.findByVisitId(visitId)
                .map(escrow -> ResponseEntity.ok(EscrowResponse.from(escrow)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/escrow/{escrowId}")
    public ResponseEntity<EscrowResponse> getById(@PathVariable UUID escrowId) {
        return ResponseEntity.ok(EscrowResponse.from(getEscrowStatusUseCase.getEscrow(escrowId)));
    }

    @PostMapping("/escrow/{escrowId}/simulate-confirm")
    public ResponseEntity<EscrowResponse> simulateConfirm(
            @PathVariable UUID escrowId,
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId
    ) {
        String actorId = AuthenticatedUserResolver.resolveActorId(headerUserId, "sandbox-user");
        return ResponseEntity.ok(EscrowResponse.from(settleEscrowUseCase.simulateConfirm(escrowId, actorId)));
    }

    @PostMapping("/escrow/{escrowId}/refund")
    public ResponseEntity<SettlementResponse> refund(
            @PathVariable UUID escrowId,
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId,
            @RequestBody(required = false) RefundRequest request
    ) {
        String actorId = AuthenticatedUserResolver.resolveActorId(headerUserId, "system-actor");
        String target = request == null || request.target() == null ? "WALLET" : request.target().toUpperCase();
        SettleEscrowUseCase.SettlementResult result = "BANK".equals(target)
                ? settleEscrowUseCase.refundToBank(escrowId, actorId)
                : settleEscrowUseCase.returnToWallet(escrowId, actorId, "Devolución solicitada por usuario ($0.00 tarifa)");
        return ResponseEntity.ok(SettlementResponse.from(result));
    }

    @GetMapping("/wallet")
    public ResponseEntity<WalletResponse> getWallet(
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId
    ) {
        String actorId = AuthenticatedUserResolver.resolveActorId(headerUserId, "guest");
        WalletUseCase.WalletSnapshot snapshot = walletUseCase.getWalletSnapshot(actorId);
        return ResponseEntity.ok(WalletResponse.from(snapshot));
    }

    public record CreateEscrowRequest(
            @NotNull UUID visitId,
            String tenantId,
            @Positive long depositAmountCents,
            String currency,
            PaymentMethodType paymentMethod
    ) {}

    public record RefundRequest(String target) {}

    public record EscrowResponse(
            UUID escrowId,
            UUID visitId,
            UUID propertyId,
            String tenantId,
            long depositAmountCents,
            long processingFeeCents,
            long totalChargedCents,
            String currency,
            String status,
            String provider,
            String paymentMethod,
            String paymentReference,
            String qrPayload,
            String paymentLink,
            String uniqueCode,
            Instant codeExpiresAt,
            String mode,
            Instant createdAt,
            Instant heldAt,
            Instant settledAt
    ) {
        static EscrowResponse from(EscrowAccount e) {
            return new EscrowResponse(
                    e.escrowAccountId(),
                    e.visitId(),
                    e.propertyId(),
                    e.tenantId(),
                    e.depositAmountCents(),
                    e.processingFeeCents(),
                    e.totalChargedCents(),
                    e.currency(),
                    e.status().name(),
                    e.provider(),
                    e.paymentMethod().name(),
                    e.paymentReference(),
                    e.qrPayload(),
                    e.paymentLink(),
                    e.uniqueCode(),
                    e.codeExpiresAt(),
                    e.mode(),
                    e.createdAt(),
                    e.heldAt(),
                    e.settledAt()
            );
        }
    }

    public record SettlementResponse(
            EscrowResponse escrow,
            long walletBalanceCents,
            long returnedToWalletCents,
            String settlementNote
    ) {
        static SettlementResponse from(SettleEscrowUseCase.SettlementResult r) {
            return new SettlementResponse(
                    r.escrow() == null ? null : EscrowResponse.from(r.escrow()),
                    r.wallet().balanceCents(),
                    r.returnedToWalletCents(),
                    r.settlementNote()
            );
        }
    }

    public record WalletTransactionResponse(
            UUID transactionId,
            String type,
            long amountCents,
            long feeCents,
            String referenceId,
            String description,
            Instant createdAt
    ) {
        static WalletTransactionResponse from(WalletTransaction tx) {
            return new WalletTransactionResponse(
                    tx.transactionId(),
                    tx.type().name(),
                    tx.amountCents(),
                    tx.feeCents(),
                    tx.referenceId(),
                    tx.description(),
                    tx.createdAt()
            );
        }
    }

    public record WalletResponse(
            String tenantId,
            long balanceCents,
            String currency,
            Instant updatedAt,
            List<WalletTransactionResponse> transactions
    ) {
        static WalletResponse from(WalletUseCase.WalletSnapshot snapshot) {
            return new WalletResponse(
                    snapshot.account().tenantId(),
                    snapshot.account().balanceCents(),
                    snapshot.account().currency(),
                    snapshot.account().updatedAt(),
                    snapshot.transactions().stream().map(WalletTransactionResponse::from).toList()
            );
        }
    }
}
