import { useEffect, useMemo, useState } from "react";
import {
  HttpBillingRepository,
  type BillingRepository,
  type EscrowDto,
  type PaymentMethodType,
  type QrPassDto,
} from "../adapters/HttpBillingRepository";
import {
  CheckCircleIcon,
  HashIcon,
  LinkIcon,
  QrIcon,
  ShieldCheckIcon,
  WalletIcon,
} from "./Icons";
import { QrMatrixSvg } from "./QrMatrixSvg";
import { useShellStore, useWalletBalanceCents } from "../stores/useShellStore";

export interface EscrowPaymentPanelProps {
  visitId: string;
  repository?: BillingRepository;
}

const defaultBillingRepository = new HttpBillingRepository();
const DEPOSIT_OPTIONS_CENTS = [1000, 2000, 5000];
const DEUNA_FEE_BPS = 200;

function formatUsd(cents: number): string {
  return `$${(cents / 100).toFixed(2)}`;
}

function computeFee(depositCents: number, method: PaymentMethodType): number {
  if (method === "ESPACIO_WALLET") {
    return 0;
  }
  return Math.round((depositCents * DEUNA_FEE_BPS) / 10000);
}

function formatCountdown(expiresAtIso: string | null, nowMs: number): string {
  if (!expiresAtIso) {
    return "03:00";
  }
  const remainingSec = Math.max(0, Math.floor((new Date(expiresAtIso).getTime() - nowMs) / 1000));
  const min = String(Math.floor(remainingSec / 60)).padStart(2, "0");
  const sec = String(remainingSec % 60).padStart(2, "0");
  return `${min}:${sec}`;
}

export function EscrowPaymentPanel({
  visitId,
  repository = defaultBillingRepository,
}: EscrowPaymentPanelProps) {
  const walletBalanceCents = useWalletBalanceCents();
  const setWalletBalanceCents = useShellStore((s) => s.setWalletBalanceCents);

  const [depositCents, setDepositCents] = useState(1000);
  const [selectedMethod, setSelectedMethod] = useState<PaymentMethodType>("DEUNA_QR");
  const [escrow, setEscrow] = useState<EscrowDto | null>(null);
  const [qrPass, setQrPass] = useState<QrPassDto | null>(null);
  const [checkInDone, setCheckInDone] = useState<{
    returnedCents: number;
    note: string;
  } | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [nowMs, setNowMs] = useState(() => Date.now());

  useEffect(() => {
    setEscrow(null);
    setQrPass(null);
    setCheckInDone(null);
    setError(null);
  }, [visitId]);

  useEffect(() => {
    if (!escrow?.codeExpiresAt || escrow.status !== "PENDING_PAYMENT") {
      return undefined;
    }
    const timer = window.setInterval(() => setNowMs(Date.now()), 1000);
    return () => window.clearInterval(timer);
  }, [escrow?.codeExpiresAt, escrow?.status]);

  useEffect(() => {
    let mounted = true;
    void repository
      .getWallet()
      .then((snap) => {
        if (mounted) {
          setWalletBalanceCents(snap.balanceCents);
        }
      })
      .catch(() => {
        // Ignore silently if guest / backend unavailable.
      });
    return () => {
      mounted = false;
    };
  }, [repository, setWalletBalanceCents]);

  const canUseWallet = (walletBalanceCents ?? 0) >= depositCents;

  const feeCents = useMemo(
    () => computeFee(depositCents, selectedMethod),
    [depositCents, selectedMethod]
  );
  const totalChargeCents = depositCents + feeCents;

  const handleCreateIntent = async () => {
    setBusy(true);
    setError(null);
    try {
      const created = await repository.createEscrowIntent({
        visitId,
        depositAmountCents: depositCents,
        paymentMethod: selectedMethod,
      });
      setEscrow(created);

      if (created.status === "HELD") {
        const pass = await repository.getQrPass(visitId);
        setQrPass(pass);
        const wallet = await repository.getWallet();
        setWalletBalanceCents(wallet.balanceCents, true);
      }
    } catch (err) {
      setError(
        err instanceof Error
          ? err.message
          : "No se pudo generar la solicitud de pago."
      );
    } finally {
      setBusy(false);
    }
  };

  const handleSimulateConfirm = async () => {
    if (!escrow) {
      return;
    }
    setBusy(true);
    setError(null);
    try {
      const confirmed = await repository.simulateConfirm(escrow.escrowId);
      setEscrow(confirmed);
      const pass = await repository.getQrPass(visitId);
      setQrPass(pass);
    } catch (err) {
      setError(
        err instanceof Error
          ? err.message
          : "No se pudo confirmar el pago simulado."
      );
    } finally {
      setBusy(false);
    }
  };

  const handleValidateCheckIn = async () => {
    if (!qrPass) {
      return;
    }
    setBusy(true);
    setError(null);
    try {
      const result = await repository.checkInWithQr(visitId, qrPass.visitCheckInToken);
      setCheckInDone({
        returnedCents: result.walletReturnedCents,
        note: result.settlementNote,
      });
      setWalletBalanceCents(result.walletBalanceCents, true);
      setEscrow((prev) =>
        prev
          ? {
              ...prev,
              status: result.escrowStatus ?? "REFUNDED_TO_WALLET",
            }
          : prev
      );
    } catch (err) {
      setError(
        err instanceof Error
          ? err.message
          : "No se pudo validar el pase QR de check-in."
      );
    } finally {
      setBusy(false);
    }
  };

  return (
    <section
      data-testid="escrow-payment-panel"
      className="esp-surface esp-qr-reveal"
      style={{ marginTop: "1.25rem" }}
      aria-label="Garantía de visita Deuna y Pase QR"
    >
      <div
        style={{
          display: "flex",
          justifyContent: "space-between",
          alignItems: "center",
          gap: "0.75rem",
          flexWrap: "wrap",
          marginBottom: "1rem",
        }}
      >
        <div>
          <h3 style={{ margin: 0, fontSize: "1.1rem", color: "var(--esp-nav)" }}>
            Garantía de Visita &amp; Pase QR
          </h3>
          <small style={{ color: "var(--esp-muted)" }}>
            Puerto agnóstico listo para Deuna (Banco Pichincha) u otras pasarelas de Ecuador.
          </small>
        </div>
        <span className="esp-mode-chip">Sandbox / Simulado</span>
      </div>

      {/* Step 1: Select amount & payment method */}
      {!escrow && (
        <div style={{ display: "grid", gap: "1rem" }}>
          <div>
            <span className="esp-label" style={{ display: "block", marginBottom: "0.45rem" }}>
              Monto de garantía
            </span>
            <div className="esp-segmented" role="group" aria-label="Monto de garantía">
              {DEPOSIT_OPTIONS_CENTS.map((amount) => (
                <button
                  key={amount}
                  type="button"
                  className={`esp-segmented__btn esp-tabular ${depositCents === amount ? "is-active" : ""}`}
                  onClick={() => setDepositCents(amount)}
                >
                  {formatUsd(amount)}
                </button>
              ))}
            </div>
          </div>

          <div>
            <span className="esp-label" style={{ display: "block", marginBottom: "0.45rem" }}>
              Método de pago
            </span>
            <div className="esp-method-tabs">
              <button
                type="button"
                className={`esp-method-tab ${selectedMethod === "DEUNA_QR" ? "is-active" : ""}`}
                onClick={() => setSelectedMethod("DEUNA_QR")}
              >
                <QrIcon />
                <span>Deuna QR</span>
              </button>
              <button
                type="button"
                className={`esp-method-tab ${selectedMethod === "DEUNA_PAYMENT_LINK" ? "is-active" : ""}`}
                onClick={() => setSelectedMethod("DEUNA_PAYMENT_LINK")}
              >
                <LinkIcon />
                <span>Link de cobro</span>
              </button>
              <button
                type="button"
                className={`esp-method-tab ${selectedMethod === "DEUNA_UNIQUE_CODE" ? "is-active" : ""}`}
                onClick={() => setSelectedMethod("DEUNA_UNIQUE_CODE")}
              >
                <HashIcon />
                <span>Código 6 díg.</span>
              </button>
            </div>

            {canUseWallet && (
              <button
                type="button"
                className={`esp-btn esp-btn--block ${selectedMethod === "ESPACIO_WALLET" ? "esp-btn--success" : "esp-btn--secondary"}`}
                style={{ marginTop: "0.6rem" }}
                onClick={() => setSelectedMethod("ESPACIO_WALLET")}
              >
                <WalletIcon />
                <span className="esp-tabular">
                  Usar saldo ESPACIO Wallet ({formatUsd(walletBalanceCents ?? 0)} disponible — $0.00 tarifa)
                </span>
              </button>
            )}
          </div>

          <div className="esp-breakdown esp-tabular">
            <div className="esp-breakdown__row">
              <span>Garantía acreditada (reutilizable)</span>
              <span>{formatUsd(depositCents)}</span>
            </div>
            <div className="esp-breakdown__row">
              <span>
                {selectedMethod === "ESPACIO_WALLET"
                  ? "Tarifa interna de reutilización"
                  : "Tarifa procesamiento Deuna (2% al recargar)"}
              </span>
              <span>{formatUsd(feeCents)}</span>
            </div>
            <div className="esp-breakdown__row esp-breakdown__total">
              <span>Total a pagar</span>
              <span>{formatUsd(totalChargeCents)}</span>
            </div>
          </div>

          <button
            type="button"
            disabled={busy}
            data-testid="create-escrow-btn"
            className="esp-btn esp-btn--primary esp-btn--block"
            onClick={() => void handleCreateIntent()}
          >
            {busy
              ? "Generando solicitud..."
              : selectedMethod === "ESPACIO_WALLET"
              ? `Reservar ${formatUsd(depositCents)} desde Wallet ($0.00 tarifa)`
              : `Generar pago Deuna por ${formatUsd(totalChargeCents)}`}
          </button>
        </div>
      )}

      {/* Step 2: Pending Deuna payment */}
      {escrow && escrow.status === "PENDING_PAYMENT" && (
        <div className="esp-qr-reveal" style={{ display: "grid", gap: "1rem" }}>
          <div className="esp-qr-frame">
            <span className="esp-status-chip esp-status-chip--warning esp-tabular">
              Pendiente de confirmación · Ref {escrow.paymentReference}
            </span>

            {escrow.paymentMethod === "DEUNA_QR" && escrow.qrPayload && (
              <>
                <QrMatrixSvg
                  value={escrow.qrPayload}
                  size={172}
                  label="Código QR dinámico Deuna sandbox"
                />
                <small style={{ color: "var(--esp-muted)", textAlign: "center" }}>
                  Escanea desde Deuna o Banca Móvil Banco Pichincha (entorno simulado).
                </small>
              </>
            )}

            {escrow.paymentMethod === "DEUNA_PAYMENT_LINK" && (
              <div style={{ width: "100%", textAlign: "center" }}>
                <p style={{ margin: "0 0 0.5rem", fontSize: "0.86rem", color: "var(--esp-muted)" }}>
                  Link de cobro dinámico generado (vigencia máxima 24h en producción):
                </p>
                <code
                  style={{
                    display: "block",
                    wordBreak: "break-all",
                    padding: "0.65rem",
                    borderRadius: 8,
                    background: "var(--esp-bg)",
                    fontSize: "0.8rem",
                    color: "var(--esp-nav)",
                  }}
                >
                  {escrow.paymentLink}
                </code>
              </div>
            )}

            {escrow.paymentMethod === "DEUNA_UNIQUE_CODE" && escrow.uniqueCode && (
              <div style={{ width: "100%", textAlign: "center" }}>
                <p style={{ margin: "0 0 0.45rem", fontSize: "0.86rem", color: "var(--esp-muted)" }}>
                  Código único de 6 dígitos (expira en{" "}
                  <strong className="esp-tabular">
                    {formatCountdown(escrow.codeExpiresAt, nowMs)}
                  </strong>
                  )
                </p>
                <div className="esp-unique-code esp-tabular">{escrow.uniqueCode}</div>
              </div>
            )}

            <div className="esp-breakdown esp-tabular" style={{ width: "100%" }}>
              <div className="esp-breakdown__row">
                <span>Garantía a acreditar</span>
                <strong>{formatUsd(escrow.depositAmountCents)}</strong>
              </div>
              <div className="esp-breakdown__row">
                <span>Tarifa Deuna (2% cobrada al recargar)</span>
                <span>{formatUsd(escrow.processingFeeCents)}</span>
              </div>
              <div className="esp-breakdown__row esp-breakdown__total">
                <span>Total cobrado</span>
                <span>{formatUsd(escrow.totalChargedCents)}</span>
              </div>
            </div>
          </div>

          <button
            type="button"
            disabled={busy}
            data-testid="simulate-deuna-confirm-btn"
            className="esp-btn esp-btn--success esp-btn--block"
            onClick={() => void handleSimulateConfirm()}
          >
            <ShieldCheckIcon />
            <span>
              {busy ? "Confirmando webhook..." : "Confirmar pago Deuna (simulado)"}
            </span>
          </button>
        </div>
      )}

      {/* Step 3: Confirmed — QR Check-In Pass */}
      {escrow && escrow.status === "HELD" && qrPass && !checkInDone && (
        <div className="esp-qr-reveal" style={{ display: "grid", gap: "1rem" }}>
          <div className="esp-qr-frame">
            <span className="esp-status-chip esp-status-chip--primary">
              Garantía retenida ({formatUsd(escrow.depositAmountCents)}) · Visita confirmada
            </span>
            <QrMatrixSvg
              value={qrPass.visitCheckInToken}
              size={180}
              label="Pase QR bilateral de check-in de visita"
            />
            <code
              data-testid="qr-checkin-token"
              style={{
                padding: "0.35rem 0.7rem",
                borderRadius: 6,
                background: "var(--esp-surface-muted)",
                fontSize: "0.78rem",
                color: "var(--esp-nav)",
              }}
            >
              {qrPass.visitCheckInToken}
            </code>
            <small style={{ color: "var(--esp-muted)", textAlign: "center", maxWidth: "42ch" }}>
              Presenta este pase al propietario al llegar. Al validarlo, tu garantía vuelve a tu
              saldo ESPACIO Wallet con <strong>$0.00</strong> de comisión.
            </small>
          </div>

          <button
            type="button"
            disabled={busy}
            data-testid="validate-qr-checkin-btn"
            className="esp-btn esp-btn--success esp-btn--block"
            onClick={() => void handleValidateCheckIn()}
          >
            <CheckCircleIcon />
            <span>{busy ? "Verificando QR..." : "Validar Check-In QR y devolver a Wallet"}</span>
          </button>
        </div>
      )}

      {/* Step 4: Verified Check-In & Returned to ESPACIO Wallet */}
      {checkInDone && (
        <div
          data-testid="checkin-complete-banner"
          className="esp-qr-frame"
          style={{ textAlign: "center", background: "var(--esp-success-bg)", borderColor: "var(--esp-success-border)" }}
        >
          <div className="esp-seal-check" aria-hidden="true">
            <svg width="28" height="28" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.6" strokeLinecap="round" strokeLinejoin="round">
              <path d="M5 13l4.5 4.5L19 7" />
            </svg>
          </div>
          <h4 style={{ margin: 0, color: "var(--esp-success-ink)", fontSize: "1.05rem" }}>
            Check-In verificado correctamente
          </h4>
          <p style={{ margin: 0, color: "var(--esp-ink)", fontSize: "0.9rem" }} className="esp-tabular">
            Se acreditaron <strong>{formatUsd(checkInDone.returnedCents)}</strong> a tu saldo
            ESPACIO Wallet (comisión: <strong>$0.00</strong>).
          </p>
          <small style={{ color: "var(--esp-muted)" }}>{checkInDone.note}</small>
        </div>
      )}

      {error && (
        <div role="alert" className="esp-alert esp-alert--danger" style={{ marginTop: "0.85rem" }}>
          <span>{error}</span>
        </div>
      )}
    </section>
  );
}
