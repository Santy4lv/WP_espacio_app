import { Component, type ErrorInfo, type ReactNode } from "react";

interface RemoteErrorBoundaryProps {
  remoteName: string;
  children: ReactNode;
  fallback?: ReactNode;
  onRetry?: () => void;
}

interface RemoteErrorBoundaryState {
  hasError: boolean;
  message: string;
}

/**
 * Isolates federated remote load or render failures so the host shell stays operational.
 */
export class RemoteErrorBoundary extends Component<
  RemoteErrorBoundaryProps,
  RemoteErrorBoundaryState
> {
  state: RemoteErrorBoundaryState = {
    hasError: false,
    message: "",
  };

  static getDerivedStateFromError(error: Error): RemoteErrorBoundaryState {
    return {
      hasError: true,
      message: error.message || "Failed to load remote module.",
    };
  }

  componentDidCatch(_error: Error, _info: ErrorInfo) {
    // Sentry instrumentation hooks in here in production.
  }

  private handleRetry = () => {
    this.setState({ hasError: false, message: "" });
    this.props.onRetry?.();
  };

  render() {
    if (this.state.hasError) {
      return (
        <div style={{ display: "grid", gap: "1rem" }}>
          <div
            role="alert"
            data-testid="remote-error-alert"
            className="esp-alert esp-alert--warning"
            style={{
              padding: "0.7rem 1rem",
              borderRadius: "var(--esp-radius-md)",
              flexWrap: "wrap",
            }}
          >
            <div style={{ flex: "1 1 280px", fontSize: "0.84rem" }}>
              <strong style={{ color: "var(--esp-warning-ink)" }}>
                Remote unavailable: {this.props.remoteName}
              </strong>
              <span style={{ marginLeft: "0.5rem", color: "var(--esp-muted)" }}>
                (Mostrando catálogo integrado en local)
              </span>
              <details style={{ marginTop: "0.25rem" }}>
                <summary style={{ cursor: "pointer", fontSize: "0.76rem", color: "var(--esp-subtle)" }}>
                  Ver detalle técnico
                </summary>
                <p style={{ margin: "0.25rem 0 0", fontSize: "0.76rem", wordBreak: "break-word" }}>
                  {this.state.message}
                </p>
              </details>
            </div>
            <button
              type="button"
              data-testid="remote-retry-button"
              onClick={this.handleRetry}
              className="esp-btn esp-btn--secondary esp-btn--sm"
            >
              Retry remote
            </button>
          </div>
          {this.props.fallback && (
            <div data-testid="remote-fallback-content">{this.props.fallback}</div>
          )}
        </div>
      );
    }

    return this.props.children;
  }
}
