import { useState } from "react";
import { zodResolver } from "@hookform/resolvers/zod";
import { useForm } from "react-hook-form";
import { Badge, Button, Card, Input, Select, Toast } from "@espacio/ui";
import {
  VISIT_TIME_SLOTS,
  visitSchedulingSchema,
  type VisitSchedulingInput,
} from "../schemas/visitScheduling.schema";
import type { VisitSchedulingRepository } from "../ports/VisitSchedulingRepository";
import { HttpVisitSchedulingRepository } from "../adapters/HttpVisitSchedulingRepository";
import { EscrowPaymentPanel } from "../components/EscrowPaymentPanel";
import { QrIcon, ShieldCheckIcon, WalletIcon } from "../components/Icons";
import { useSelectedPropertyId } from "../stores/useShellStore";
import { useVisitSchedulingViewModel } from "../viewmodels/useVisitSchedulingViewModel";

export interface PropertyOption {
  id: string;
  label: string;
}

export interface VisitSchedulingViewProps {
  repository?: VisitSchedulingRepository;
  properties?: PropertyOption[];
}

const defaultVisitSchedulingRepository = new HttpVisitSchedulingRepository();

const DEFAULT_PROPERTIES: PropertyOption[] = [
  { id: "00000000-0000-4000-8000-000000000001", label: "Fallback property (QA/DEV UUID 0001)" },
  { id: "00000000-0000-4000-8000-000000000002", label: "Fallback property (QA/DEV UUID 0002)" },
  { id: "00000000-0000-4000-8000-000000000003", label: "Fallback property (QA/DEV UUID 0003)" },
];

function getTomorrowDate(): string {
  const date = new Date();
  date.setDate(date.getDate() + 1);
  return date.toISOString().slice(0, 10);
}

/**
 * Visit Scheduling + Deuna Escrow + Bilateral QR Check-In flow.
 */
export function VisitSchedulingView({
  repository = defaultVisitSchedulingRepository,
  properties = DEFAULT_PROPERTIES,
}: VisitSchedulingViewProps) {
  const selectedPropertyId = useSelectedPropertyId();
  const vm = useVisitSchedulingViewModel(repository);
  const [submittedEmail, setSubmittedEmail] = useState<string | null>(null);

  const form = useForm<VisitSchedulingInput>({
    resolver: zodResolver(visitSchedulingSchema),
    defaultValues: {
      propertyId: selectedPropertyId ?? "",
      visitDate: getTomorrowDate(),
      timeSlot: "09:00-10:00",
      visitorName: "",
      visitorEmail: "",
      visitorPhone: "",
      notes: "",
    },
    mode: "onBlur",
  });

  const onSubmit = async (values: VisitSchedulingInput) => {
    setSubmittedEmail(null);
    const accepted = await vm.submit(values);
    if (!accepted) {
      return;
    }
    setSubmittedEmail(values.visitorEmail);
    form.reset({
      propertyId: values.propertyId,
      visitDate: values.visitDate,
      timeSlot: values.timeSlot,
      visitorName: "",
      visitorEmail: "",
      visitorPhone: "",
      notes: "",
    });
  };

  return (
    <section
      aria-label="Visit Scheduling"
      className="esp-view-enter"
      style={{ marginBottom: "1.5rem" }}
    >
      <div className="esp-page-header">
        <div>
          <h2 className="esp-page-title" style={{ color: vm.tokens.primary }}>
            Schedule Visit
          </h2>
          <p className="esp-page-subtitle">
            Book a verified visit for an existing property. Fields marked with * are required.
          </p>
        </div>
        <span data-testid="visit-network-indicator">
          <Badge tone={vm.isQueuedOffline || !vm.isOnline ? "danger" : "success"}>
            {vm.isQueuedOffline || !vm.isOnline
              ? "Queued offline — will sync automatically when reconnected"
              : "Online"}
          </Badge>
        </span>
      </div>

      <div className="esp-split">
        <Card>
          <form onSubmit={form.handleSubmit(onSubmit)} noValidate className="esp-form">
            <Select
              id="visit-property-select"
              label="Property *"
              aria-label="Property"
              options={[
                { value: "", label: "Select an existing property" },
                ...properties.map((p) => ({ value: p.id, label: p.label })),
              ]}
              error={form.formState.errors.propertyId?.message}
              {...form.register("propertyId")}
            />

            <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(160px, 1fr))", gap: "0.75rem" }}>
              <Input
                id="visit-date-input"
                label="Visit date *"
                aria-label="Visit date"
                type="date"
                error={form.formState.errors.visitDate?.message}
                {...form.register("visitDate")}
              />

              <Select
                id="visit-slot-select"
                label="Time slot *"
                aria-label="Time slot"
                options={VISIT_TIME_SLOTS.map((slot) => ({ value: slot, label: slot }))}
                error={form.formState.errors.timeSlot?.message}
                {...form.register("timeSlot")}
              />
            </div>

            <Input
              id="visit-name-input"
              label="Full name *"
              aria-label="Full name"
              type="text"
              error={form.formState.errors.visitorName?.message}
              {...form.register("visitorName")}
            />

            <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(180px, 1fr))", gap: "0.75rem" }}>
              <Input
                id="visit-email-input"
                label="Email *"
                aria-label="Email"
                type="email"
                error={form.formState.errors.visitorEmail?.message}
                {...form.register("visitorEmail")}
              />

              <Input
                id="visit-phone-input"
                label="Phone *"
                aria-label="Phone"
                type="tel"
                placeholder="+593 99 999 9999"
                error={form.formState.errors.visitorPhone?.message}
                {...form.register("visitorPhone")}
              />
            </div>

            <div className="espacio-field">
              <label className="espacio-field__label" htmlFor="visit-notes-input">
                Notes (optional)
              </label>
              <textarea
                id="visit-notes-input"
                aria-label="Notes"
                rows={3}
                className="espacio-field__control"
                {...form.register("notes")}
              />
              {form.formState.errors.notes && (
                <small role="alert" className="espacio-field__error">
                  {form.formState.errors.notes.message}
                </small>
              )}
            </div>

            <div>
              <Button type="submit" variant="primary" disabled={vm.status === "submitting"}>
                {vm.status === "submitting" ? "Scheduling..." : "Schedule visit"}
              </Button>
            </div>
          </form>

          {vm.status === "queued" && (
            <div data-testid="visit-scheduling-queued" style={{ marginTop: "0.85rem" }}>
              <Toast tone="warning" message="Queued offline — will sync automatically when reconnected" />
            </div>
          )}

          {vm.status === "error" && vm.error && vm.isConflictError && (
            <div
              data-testid="visit-scheduling-conflict"
              role="alert"
              className="esp-alert esp-alert--warning"
              style={{ marginTop: "0.85rem", flexDirection: "column", alignItems: "flex-start" }}
            >
              <Toast tone="warning" message="Time slot conflict (HTTP 409 — 10-minute Redis lock)" />
              <p style={{ margin: "0.25rem 0 0" }}>{vm.error}</p>
              <small style={{ color: vm.tokens.text }}>
                Your form entries were preserved. Select another time slot and submit again.
              </small>
            </div>
          )}

          {vm.status === "error" && vm.error && !vm.isConflictError && (
            <p role="alert" className="espacio-field__error" style={{ marginTop: "0.85rem" }}>
              {vm.error}
            </p>
          )}

          {vm.status === "success" && vm.result && (
            <div
              data-testid="visit-scheduling-success"
              className="esp-alert esp-alert--success"
              style={{ marginTop: "0.85rem", flexDirection: "column", alignItems: "flex-start" }}
            >
              <Toast tone="success" message="Visit scheduled" />
              <p style={{ margin: "0.25rem 0 0", fontSize: "0.85rem" }}>
                Visit {vm.result.visitId} for property {vm.result.propertyId} on {vm.result.visitDate} ({vm.result.timeSlot}).
              </p>
              {submittedEmail && (
                <p style={{ margin: "0.15rem 0 0", fontSize: "0.82rem" }}>
                  Confirmation target: {submittedEmail}
                </p>
              )}
            </div>
          )}
        </Card>

        <div>
          {vm.status === "success" && vm.result ? (
            <EscrowPaymentPanel visitId={vm.result.visitId} />
          ) : (
            <aside className="esp-surface" style={{ display: "grid", gap: "1rem" }}>
              <h3 style={{ margin: 0, fontSize: "1.05rem", color: "var(--esp-nav)" }}>
                Cómo funciona la garantía de visita
              </h3>
              <ul className="esp-auth-points">
                <li>
                  <span className="esp-auth-icon">
                    <WalletIcon />
                  </span>
                  <div>
                    <strong>1. Reserva y tarifa única</strong>
                    <br />
                    Al recargar con Deuna se añade el 2% de procesamiento (ej. $10.00 + $0.20 = $10.20).
                  </div>
                </li>
                <li>
                  <span className="esp-auth-icon">
                    <ShieldCheckIcon />
                  </span>
                  <div>
                    <strong>2. Pago y confirmación</strong>
                    <br />
                    Genera tu QR dinámico, link de cobro o código único de 6 dígitos (3 min) en modo sandbox.
                  </div>
                </li>
                <li>
                  <span className="esp-auth-icon">
                    <QrIcon />
                  </span>
                  <div>
                    <strong>3. Check-In QR y saldo reutilizable</strong>
                    <br />
                    Al validar tu llegada, el 100% de tu garantía regresa a ESPACIO Wallet con <strong>$0.00</strong> de tarifa.
                  </div>
                </li>
              </ul>
            </aside>
          )}
        </div>
      </div>
    </section>
  );
}
