import { useState } from "react";
import { useMutation } from "@tanstack/react-query";
import {
  useNetworkSyncState,
  useShellFilters,
  useShellStore,
} from "../stores/useShellStore";

/**
 * Compact 3-tier state status bar (useState + Zustand + TanStack Query offlineFirst).
 */
export function NetworkSyncBanner() {
  const [isDetailsOpen, setIsDetailsOpen] = useState(false);
  const { isOnline, pendingMutationsCount, lastSyncedAt } = useNetworkSyncState();
  const { environmentFilter } = useShellFilters();
  const setEnvironmentFilter = useShellStore((s) => s.setEnvironmentFilter);

  const syncProbeMutation = useMutation({
    mutationKey: ["offline-sync-probe"],
    networkMode: "online",
    mutationFn: async (timestamp: string) => ({ syncedAt: timestamp }),
    onSuccess: () => {
      useShellStore.getState().markSyncedNow();
    },
  });

  return (
    <section
      data-testid="network-sync-banner"
      className="esp-session-bar"
      style={{
        flexDirection: "column",
        alignItems: "stretch",
        padding: "0.55rem 0.9rem",
        marginBottom: "0.65rem",
      }}
    >
      <div
        style={{
          display: "flex",
          alignItems: "center",
          justifyContent: "space-between",
          flexWrap: "wrap",
          gap: "0.65rem",
        }}
      >
        <div style={{ display: "flex", alignItems: "center", gap: "0.65rem" }}>
          <span
            data-testid="network-status-badge"
            className={`esp-status-chip ${
              isOnline ? "esp-status-chip--success" : "esp-status-chip--danger"
            }`}
          >
            {isOnline ? "Online" : "Offline (Local Cache Active)"}
          </span>
          <span style={{ fontSize: "0.82rem", color: "var(--esp-muted)" }} className="esp-tabular">
            Pending Sync: <strong>{pendingMutationsCount}</strong>
          </span>
        </div>

        <div style={{ display: "flex", alignItems: "center", gap: "0.45rem", flexWrap: "wrap" }}>
          <select
            aria-label="Environment filter"
            value={environmentFilter}
            onChange={(e) =>
              setEnvironmentFilter(e.target.value as "all" | "local" | "qa" | "prod")
            }
            className="esp-input"
            style={{ width: "auto", padding: "0.3rem 0.6rem", fontSize: "0.8rem" }}
          >
            <option value="all">All Envs</option>
            <option value="local">LOCAL</option>
            <option value="qa">QA</option>
            <option value="prod">PROD</option>
          </select>

          <button
            type="button"
            className="esp-btn esp-btn--secondary esp-btn--sm"
            onClick={() => syncProbeMutation.mutate(new Date().toISOString())}
          >
            Queue Sync Check
          </button>

          <button
            type="button"
            className="esp-btn esp-btn--ghost esp-btn--sm"
            onClick={() => setIsDetailsOpen((prev) => !prev)}
          >
            {isDetailsOpen ? "Hide State Info" : "State Info"}
          </button>
        </div>
      </div>

      {isDetailsOpen && (
        <div
          style={{
            marginTop: "0.35rem",
            paddingTop: "0.5rem",
            borderTop: "1px solid var(--esp-border)",
            fontSize: "0.78rem",
            color: "var(--esp-muted)",
          }}
        >
          Tier 1: <code>useState</code> · Tier 2: <code>Zustand</code> · Tier 3:{" "}
          <code>TanStack Query (offlineFirst + localStorage)</code> · Last Sync:{" "}
          {lastSyncedAt ?? "Not synced yet"}
        </div>
      )}
    </section>
  );
}
