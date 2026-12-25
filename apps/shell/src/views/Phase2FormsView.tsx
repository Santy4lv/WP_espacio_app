import { useState } from "react";
import { zodResolver } from "@hookform/resolvers/zod";
import { useForm } from "react-hook-form";
import { ESPACIO_THEME_TOKENS } from "@espacio/ui";
import {
  spaceFitEvaluatorSchema,
  visitBookingSchema,
  type SpaceFitEvaluatorInput,
  type VisitBookingInput,
} from "../schemas/phase2Forms";

/**
 * Props for {@link Phase2FormsView}.
 */
export interface Phase2FormsViewProps {
  /**
   * Controls whether the legacy Sprint 2 visit-booking card (INV-03) is rendered.
   * Hidden on `/visits` to avoid duplicating the Sprint 3 VisitSchedulingView.
   */
  showLegacyVisitBooking?: boolean;
}

/**
 * Phase 2 interactive forms validated with Zod + React Hook Form (register + handleSubmit).
 *
 * @param props - Optional rendering flags for legacy sections.
 * @returns Phase 2 forms section.
 */
export function Phase2FormsView({ showLegacyVisitBooking = true }: Phase2FormsViewProps) {
  const [spaceFitResult, setSpaceFitResult] = useState<string | null>(null);
  const [bookingResult, setBookingResult] = useState<string | null>(null);

  const spaceFitForm = useForm<SpaceFitEvaluatorInput>({
    resolver: zodResolver(spaceFitEvaluatorSchema),
    defaultValues: {
      widthMeters: 4,
      lengthMeters: 6,
      heightMeters: 3,
    },
  });

  const bookingForm = useForm<VisitBookingInput>({
    resolver: zodResolver(visitBookingSchema),
    defaultValues: {
      propertyCode: "ESP-2026-01",
      visitorName: "",
      visitorEmail: "",
      preferredSlot: "",
    },
  });

  const onSpaceFitSubmit = (values: SpaceFitEvaluatorInput) => {
    const areaSqm = (values.widthMeters * values.lengthMeters).toFixed(2);
    setSpaceFitResult(
      `Space-Fit validated: ${areaSqm} m² footprint, ${values.heightMeters} m height.`
    );
  };

  const onBookingSubmit = (values: VisitBookingInput) => {
    setBookingResult(
      `Visit request queued for ${values.propertyCode} (${values.visitorEmail}).`
    );
  };

  return (
    <section
      aria-label="Phase 2 Validation Forms"
      className="esp-view-enter"
      style={{
        display: "grid",
        gridTemplateColumns: "repeat(auto-fit, minmax(20rem, 1fr))",
        gap: "1.25rem",
        marginBottom: "1.5rem",
      }}
    >
      <form
        onSubmit={spaceFitForm.handleSubmit(onSpaceFitSubmit)}
        noValidate
        className="esp-surface esp-form"
      >
        <div>
          <h2 style={{ margin: 0, fontSize: "1.2rem", color: "var(--esp-nav)", fontWeight: 700 }}>
            Space-Fit Evaluator (INV-02)
          </h2>
          <p style={{ margin: "0.25rem 0 0", fontSize: "0.86rem", color: "var(--esp-muted)" }}>
            Verifica rápidamente el área útil y altura libre de un espacio antes de agendar tu visita.
          </p>
        </div>

        <label className="esp-field">
          <span className="esp-label">Width (m)</span>
          <input
            type="number"
            step="0.1"
            className="esp-input esp-tabular"
            {...spaceFitForm.register("widthMeters")}
          />
          {spaceFitForm.formState.errors.widthMeters && (
            <small role="alert" style={{ color: "var(--esp-danger-ink)" }}>
              {spaceFitForm.formState.errors.widthMeters.message}
            </small>
          )}
        </label>

        <label className="esp-field">
          <span className="esp-label">Length (m)</span>
          <input
            type="number"
            step="0.1"
            className="esp-input esp-tabular"
            {...spaceFitForm.register("lengthMeters")}
          />
          {spaceFitForm.formState.errors.lengthMeters && (
            <small role="alert" style={{ color: "var(--esp-danger-ink)" }}>
              {spaceFitForm.formState.errors.lengthMeters.message}
            </small>
          )}
        </label>

        <label className="esp-field">
          <span className="esp-label">Clear Height (m)</span>
          <input
            type="number"
            step="0.1"
            className="esp-input esp-tabular"
            {...spaceFitForm.register("heightMeters")}
          />
          {spaceFitForm.formState.errors.heightMeters && (
            <small role="alert" style={{ color: "var(--esp-danger-ink)" }}>
              {spaceFitForm.formState.errors.heightMeters.message}
            </small>
          )}
        </label>

        <div>
          <button type="submit" className="esp-btn esp-btn--primary">
            Evaluate Fit
          </button>
        </div>

        {spaceFitResult && (
          <p data-testid="space-fit-success" className="esp-alert esp-alert--success esp-tabular" style={{ margin: 0 }}>
            {spaceFitResult}
          </p>
        )}
      </form>

      {showLegacyVisitBooking && (
      <form
        onSubmit={bookingForm.handleSubmit(onBookingSubmit)}
        noValidate
        style={{
          padding: "1.25rem",
          borderRadius: "0.75rem",
          border: `1px solid ${ESPACIO_THEME_TOKENS.border}`,
          backgroundColor: ESPACIO_THEME_TOKENS.surface,
        }}
      >
        <h2 style={{ marginTop: 0, fontSize: "1.05rem", color: ESPACIO_THEME_TOKENS.primary }}>
          Schedule Verified Visit (INV-03)
        </h2>

        <label style={{ display: "block", marginBottom: "0.75rem" }}>
          <span>Property QR Code</span>
          <input
            type="text"
            {...bookingForm.register("propertyCode")}
            style={{ width: "100%", padding: "0.45rem", marginTop: "0.25rem" }}
          />
          {bookingForm.formState.errors.propertyCode && (
            <small role="alert" style={{ color: ESPACIO_THEME_TOKENS.danger }}>
              {bookingForm.formState.errors.propertyCode.message}
            </small>
          )}
        </label>

        <label style={{ display: "block", marginBottom: "0.75rem" }}>
          <span>Full Name</span>
          <input
            type="text"
            {...bookingForm.register("visitorName")}
            style={{ width: "100%", padding: "0.45rem", marginTop: "0.25rem" }}
          />
          {bookingForm.formState.errors.visitorName && (
            <small role="alert" style={{ color: ESPACIO_THEME_TOKENS.danger }}>
              {bookingForm.formState.errors.visitorName.message}
            </small>
          )}
        </label>

        <label style={{ display: "block", marginBottom: "0.75rem" }}>
          <span>Email</span>
          <input
            type="email"
            {...bookingForm.register("visitorEmail")}
            style={{ width: "100%", padding: "0.45rem", marginTop: "0.25rem" }}
          />
          {bookingForm.formState.errors.visitorEmail && (
            <small role="alert" style={{ color: ESPACIO_THEME_TOKENS.danger }}>
              {bookingForm.formState.errors.visitorEmail.message}
            </small>
          )}
        </label>

        <label style={{ display: "block", marginBottom: "0.75rem" }}>
          <span>Preferred Time Slot</span>
          <input
            type="text"
            placeholder="2026-12-05T10:00"
            {...bookingForm.register("preferredSlot")}
            style={{ width: "100%", padding: "0.45rem", marginTop: "0.25rem" }}
          />
          {bookingForm.formState.errors.preferredSlot && (
            <small role="alert" style={{ color: ESPACIO_THEME_TOKENS.danger }}>
              {bookingForm.formState.errors.preferredSlot.message}
            </small>
          )}
        </label>

        <button
          type="submit"
          style={{
            backgroundColor: ESPACIO_THEME_TOKENS.accent,
            color: ESPACIO_THEME_TOKENS.surface,
            border: "none",
            borderRadius: "0.5rem",
            padding: "0.55rem 1rem",
            cursor: "pointer",
          }}
        >
          Request Visit
        </button>

        {bookingResult && (
          <p data-testid="booking-success" style={{ color: ESPACIO_THEME_TOKENS.accent }}>
            {bookingResult}
          </p>
        )}
      </form>
      )}
    </section>
  );
}
