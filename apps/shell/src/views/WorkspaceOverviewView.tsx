import type { WorkspaceRepository } from "../ports/WorkspaceRepository";
import { useWorkspaceViewModel } from "../viewmodels/useWorkspaceViewModel";

interface WorkspaceOverviewViewProps {
  repository: WorkspaceRepository;
}

/**
 * Pure MVVM View rendering workspace summary state using unified ESPACIO tokens.
 */
export function WorkspaceOverviewView({ repository }: WorkspaceOverviewViewProps) {
  const { status, data, error, reload } = useWorkspaceViewModel(repository);

  if (status === "loading") {
    return (
      <section aria-busy="true" className="esp-surface esp-view-enter" style={{ color: "var(--esp-muted)" }}>
        Loading workspace telemetry...
      </section>
    );
  }

  if (status === "error" || !data) {
    return (
      <section role="alert" className="esp-alert esp-alert--danger esp-view-enter">
        <span>
          <strong>Workspace status unavailable:</strong> {error ?? "Unknown error"}
        </span>
        <button type="button" className="esp-btn esp-btn--danger-ghost esp-btn--sm" onClick={() => void reload()}>
          Retry
        </button>
      </section>
    );
  }

  return (
    <section
      data-testid="workspace-overview"
      className="esp-surface esp-view-enter"
      style={{
        display: "flex",
        justifyContent: "space-between",
        alignItems: "center",
        flexWrap: "wrap",
        gap: "1rem",
      }}
    >
      <div>
        <div style={{ fontSize: "0.78rem", fontWeight: 700, color: "var(--esp-primary)" }}>
          ENVIRONMENT: {data.environment.toUpperCase()}
        </div>
        <div style={{ fontWeight: 700, fontSize: "1.05rem", color: "var(--esp-nav)", marginTop: "0.2rem" }} className="esp-tabular">
          Active Listings: {data.activeListings} · Verified Spaces: {data.verifiedSpaces}
        </div>
      </div>
      <span className={`esp-status-chip ${data.gatewayHealthy ? "esp-status-chip--success" : "esp-status-chip--warning"}`}>
        {data.gatewayHealthy ? "Gateway Healthy" : "Gateway Degraded"}
      </span>
    </section>
  );
}
