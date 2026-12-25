import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, describe, expect, it, vi } from "vitest";
import { AuthView } from "../src/views/AuthView";
import { EscrowPaymentPanel } from "../src/components/EscrowPaymentPanel";
import type { AuthRepository } from "../src/adapters/HttpAuthRepository";
import type { BillingRepository } from "../src/adapters/HttpBillingRepository";
import { useShellStore } from "../src/stores/useShellStore";

afterEach(() => {
  cleanup();
  sessionStorage.clear();
  useShellStore.getState().clearAuthSession();
  vi.restoreAllMocks();
});

describe("AuthView (username + password, no email)", () => {
  it("registers a user with username/password and updates shell store without email input", async () => {
    const repo: AuthRepository = {
      register: vi.fn().mockResolvedValue({
        accessToken: "mock.jwt.token",
        tokenType: "Bearer",
        expiresAt: "2026-12-26T00:00:00Z",
        user: {
          userId: "user-123",
          username: "santiago_ec",
          role: "TENANT",
          createdAt: "2026-12-25T00:00:00Z",
        },
      }),
      login: vi.fn(),
    };
    const onRedirect = vi.fn();

    render(
      <MemoryRouter>
        <AuthView repository={repo} onSuccessRedirect={onRedirect} />
      </MemoryRouter>
    );

    expect(screen.queryByLabelText(/email|correo/i)).toBeNull();

    fireEvent.change(screen.getByLabelText("Usuario"), { target: { value: "Santiago_EC" } });
    fireEvent.change(screen.getByLabelText("Contraseña"), { target: { value: "Secret123" } });
    fireEvent.click(screen.getByTestId("auth-submit-btn"));

    await waitFor(() => {
      expect(repo.register).toHaveBeenCalledWith({
        username: "santiago_ec",
        password: "Secret123",
        role: "TENANT",
      });
      expect(useShellStore.getState().authSession.displayName).toBe("santiago_ec");
      expect(onRedirect).toHaveBeenCalledTimes(1);
    });
  });
});

describe("EscrowPaymentPanel (Deuna 2% fee-on-topup + QR Check-In + $0 Wallet return)", () => {
  it("runs create -> simulate confirm -> QR check-in -> credits ESPACIO Wallet", async () => {
    const billingRepo: BillingRepository = {
      getWallet: vi.fn().mockResolvedValue({
        tenantId: "u-1",
        balanceCents: 0,
        currency: "USD",
        updatedAt: "2026-12-25T00:00:00Z",
        transactions: [],
      }),
      createEscrowIntent: vi.fn().mockResolvedValue({
        escrowId: "esc-1",
        visitId: "visit-1",
        propertyId: "prop-1",
        tenantId: "u-1",
        depositAmountCents: 1000,
        processingFeeCents: 20,
        totalChargedCents: 1020,
        currency: "USD",
        status: "PENDING_PAYMENT",
        provider: "DEUNA",
        paymentMethod: "DEUNA_QR",
        paymentReference: "deuna_sim_abc",
        qrPayload: "DEUNA|SIM|ESPACIO",
        paymentLink: "https://deuna-sandbox.espacio.local/pay/abc",
        uniqueCode: "654321",
        codeExpiresAt: new Date(Date.now() + 180_000).toISOString(),
        mode: "simulated",
        createdAt: "2026-12-25T00:00:00Z",
        heldAt: null,
        settledAt: null,
      }),
      simulateConfirm: vi.fn().mockResolvedValue({
        escrowId: "esc-1",
        visitId: "visit-1",
        propertyId: "prop-1",
        tenantId: "u-1",
        depositAmountCents: 1000,
        processingFeeCents: 20,
        totalChargedCents: 1020,
        currency: "USD",
        status: "HELD",
        provider: "DEUNA",
        paymentMethod: "DEUNA_QR",
        paymentReference: "deuna_sim_abc",
        qrPayload: "DEUNA|SIM|ESPACIO",
        paymentLink: null,
        uniqueCode: null,
        codeExpiresAt: null,
        mode: "simulated",
        createdAt: "2026-12-25T00:00:00Z",
        heldAt: "2026-12-25T00:01:00Z",
        settledAt: null,
      }),
      getQrPass: vi.fn().mockResolvedValue({
        visitId: "visit-1",
        propertyId: "prop-1",
        status: "CONFIRMED",
        visitCheckInToken: "ESPQR-TEST123",
        expiresAt: "2026-12-26T00:00:00Z",
      }),
      checkInWithQr: vi.fn().mockResolvedValue({
        visit: { visitId: "visit-1", status: "CHECKED_IN", visitCheckInToken: "ESPQR-TEST123" },
        walletReturnedCents: 1000,
        walletBalanceCents: 1000,
        escrowStatus: "REFUNDED_TO_WALLET",
        settlementNote: "Devuelto sin comisión.",
      }),
      refundEscrow: vi.fn(),
    };

    render(<EscrowPaymentPanel visitId="visit-1" repository={billingRepo} />);

    expect(screen.getByText("$10.20")).toBeTruthy();
    fireEvent.click(screen.getByTestId("create-escrow-btn"));

    await waitFor(() => {
      expect(screen.getByTestId("simulate-deuna-confirm-btn")).toBeTruthy();
    });

    fireEvent.click(screen.getByTestId("simulate-deuna-confirm-btn"));

    await waitFor(() => {
      expect(screen.getByTestId("qr-checkin-token").textContent).toBe("ESPQR-TEST123");
    });

    fireEvent.click(screen.getByTestId("validate-qr-checkin-btn"));

    await waitFor(() => {
      expect(screen.getByTestId("checkin-complete-banner")).toBeTruthy();
      expect(useShellStore.getState().walletBalanceCents).toBe(1000);
    });
  });
});
