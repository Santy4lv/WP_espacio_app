import { GatewayClient } from "./GatewayClient";

export type PaymentMethodType =
  | "DEUNA_QR"
  | "DEUNA_PAYMENT_LINK"
  | "DEUNA_UNIQUE_CODE"
  | "ESPACIO_WALLET";

export interface EscrowDto {
  escrowId: string;
  visitId: string;
  propertyId: string;
  tenantId: string;
  depositAmountCents: number;
  processingFeeCents: number;
  totalChargedCents: number;
  currency: string;
  status: string;
  provider: string;
  paymentMethod: PaymentMethodType;
  paymentReference: string;
  qrPayload: string | null;
  paymentLink: string | null;
  uniqueCode: string | null;
  codeExpiresAt: string | null;
  mode: string;
  createdAt: string;
  heldAt: string | null;
  settledAt: string | null;
}

export interface WalletTransactionDto {
  transactionId: string;
  type: string;
  amountCents: number;
  feeCents: number;
  referenceId: string | null;
  description: string;
  createdAt: string;
}

export interface WalletSnapshotDto {
  tenantId: string;
  balanceCents: number;
  currency: string;
  updatedAt: string;
  transactions: WalletTransactionDto[];
}

export interface QrPassDto {
  visitId: string;
  propertyId: string;
  status: string;
  visitCheckInToken: string;
  expiresAt: string;
}

export interface CheckInResultDto {
  visit: {
    visitId: string;
    status: string;
    visitCheckInToken: string | null;
  };
  walletReturnedCents: number;
  walletBalanceCents: number;
  escrowStatus: string | null;
  settlementNote: string;
}

export interface SettlementResultDto {
  escrow: EscrowDto | null;
  walletBalanceCents: number;
  returnedToWalletCents: number;
  settlementNote: string;
}

export interface BillingRepository {
  createEscrowIntent(input: {
    visitId: string;
    depositAmountCents: number;
    paymentMethod: PaymentMethodType;
    idempotencyKey?: string;
  }): Promise<EscrowDto>;
  simulateConfirm(escrowId: string): Promise<EscrowDto>;
  getQrPass(visitId: string): Promise<QrPassDto>;
  checkInWithQr(visitId: string, token: string): Promise<CheckInResultDto>;
  refundEscrow(escrowId: string, target: "WALLET" | "BANK"): Promise<SettlementResultDto>;
  getWallet(): Promise<WalletSnapshotDto>;
}

export class HttpBillingRepository implements BillingRepository {
  private readonly client: GatewayClient;

  constructor(client: GatewayClient = new GatewayClient()) {
    this.client = client;
  }

  createEscrowIntent(input: {
    visitId: string;
    depositAmountCents: number;
    paymentMethod: PaymentMethodType;
    idempotencyKey?: string;
  }): Promise<EscrowDto> {
    const headers: Record<string, string> = {};
    if (input.idempotencyKey) {
      headers["Idempotency-Key"] = input.idempotencyKey;
    }
    return this.client.request<EscrowDto>("/api/v1/billing/escrow/intent", {
      method: "POST",
      headers,
      body: JSON.stringify({
        visitId: input.visitId,
        depositAmountCents: input.depositAmountCents,
        currency: "USD",
        paymentMethod: input.paymentMethod,
      }),
    });
  }

  simulateConfirm(escrowId: string): Promise<EscrowDto> {
    return this.client.request<EscrowDto>(
      `/api/v1/billing/escrow/${escrowId}/simulate-confirm`,
      { method: "POST" }
    );
  }

  getQrPass(visitId: string): Promise<QrPassDto> {
    return this.client.request<QrPassDto>(`/api/v1/visits/${visitId}/qr-pass`);
  }

  checkInWithQr(visitId: string, token: string): Promise<CheckInResultDto> {
    return this.client.request<CheckInResultDto>(`/api/v1/visits/${visitId}/check-in`, {
      method: "POST",
      body: JSON.stringify({ token }),
    });
  }

  refundEscrow(escrowId: string, target: "WALLET" | "BANK"): Promise<SettlementResultDto> {
    return this.client.request<SettlementResultDto>(
      `/api/v1/billing/escrow/${escrowId}/refund`,
      {
        method: "POST",
        body: JSON.stringify({ target }),
      }
    );
  }

  getWallet(): Promise<WalletSnapshotDto> {
    return this.client.request<WalletSnapshotDto>("/api/v1/billing/wallet");
  }
}
