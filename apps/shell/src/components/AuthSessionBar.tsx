import { useEffect, useMemo, useState } from "react";
import {
  buildKeycloakLogoutUrl,
  clearPersistedAuthSession,
  completeKeycloakCallbackIfPresent,
  loadPersistedAuthSession,
  startKeycloakLogin,
} from "../auth/keycloakOidc";
import { HttpBillingRepository } from "../adapters/HttpBillingRepository";
import { UserIcon, WalletIcon } from "./Icons";
import { resolveGatewayConfig } from "../config/gatewayConfig";
import {
  useAuthProvider,
  useAuthSession,
  useShellStore,
  useWalletBalanceCents,
  useWalletPulseKey,
} from "../stores/useShellStore";

export interface AuthSessionBarProps {
  /** Optional navigation callback used for Keycloak redirects (injectable for tests). */
  onNavigate?: (url: string) => void;
  /** Optional fetch implementation for OIDC token exchange (injectable for tests). */
  fetchFn?: typeof fetch;
  /** Optional SPA navigation handler to open /auth without requiring Router context in isolated tests. */
  onOpenAuth?: () => void;
}

const defaultBillingRepository = new HttpBillingRepository();

function getRedirectUri(): string {
  if (typeof window === "undefined") {
    return "http://localhost:5000/";
  }
  return `${window.location.origin}${window.location.pathname}`;
}

function stripOAuthQueryParams(): void {
  if (typeof window === "undefined" || !window.history?.replaceState) {
    return;
  }
  const cleanUrl = `${window.location.origin}${window.location.pathname}${window.location.hash}`;
  window.history.replaceState({}, document.title, cleanUrl);
}

function formatUsd(cents: number): string {
  return `$${(cents / 100).toFixed(2)}`;
}

/**
 * Authenticated session bar backed by Zustand authSession state, sessionStorage persistence,
 * local username/password JWT sessions, and Keycloak OIDC Authorization Code + PKCE.
 */
export function AuthSessionBar({ onNavigate, fetchFn, onOpenAuth }: AuthSessionBarProps = {}) {
  const [isProcessingOidc, setIsProcessingOidc] = useState(false);
  const [idTokenHint, setIdTokenHint] = useState<string | null>(null);

  const authSession = useAuthSession();
  const authProvider = useAuthProvider();
  const walletBalanceCents = useWalletBalanceCents();
  const walletPulseKey = useWalletPulseKey();

  const setAuthSession = useShellStore((s) => s.setAuthSession);
  const setAuthError = useShellStore((s) => s.setAuthError);
  const clearAuthSession = useShellStore((s) => s.clearAuthSession);
  const setWalletBalanceCents = useShellStore((s) => s.setWalletBalanceCents);
  const config = useMemo(() => resolveGatewayConfig(), []);

  useEffect(() => {
    let active = true;

    const persisted = loadPersistedAuthSession();
    if (persisted && !useShellStore.getState().authSession.isAuthenticated) {
      const savedProvider =
        sessionStorage.getItem("ESPACIO_AUTH_PROVIDER") === "local" ? "local" : "keycloak";
      setAuthSession(persisted.session, savedProvider);
      setIdTokenHint(persisted.idToken ?? null);
    }

    if (typeof window !== "undefined" && window.location.search) {
      const search = window.location.search;
      const params = new URLSearchParams(search);
      if (params.has("code") || params.has("error")) {
        setIsProcessingOidc(true);
        void completeKeycloakCallbackIfPresent(
          config,
          search,
          getRedirectUri(),
          fetchFn
        )
          .then((result) => {
            if (!active) {
              return;
            }
            if (result.status === "authenticated") {
              sessionStorage.setItem("ESPACIO_AUTH_PROVIDER", "keycloak");
              setAuthSession(result.session, "keycloak");
              setIdTokenHint(result.idToken);
              stripOAuthQueryParams();
            } else if (result.status === "error") {
              setAuthError(result.error);
              stripOAuthQueryParams();
            }
          })
          .finally(() => {
            if (active) {
              setIsProcessingOidc(false);
            }
          });
      }
    }

    return () => {
      active = false;
    };
  }, [config, fetchFn, setAuthError, setAuthSession]);

  useEffect(() => {
    if (!authSession.isAuthenticated || !authSession.accessToken || authProvider !== "local") {
      return undefined;
    }
    let active = true;
    void defaultBillingRepository
      .getWallet()
      .then((snap) => {
        if (active) {
          setWalletBalanceCents(snap.balanceCents);
        }
      })
      .catch(() => {
        // Wallet fetch is best-effort when running without live backend.
      });
    return () => {
      active = false;
    };
  }, [authProvider, authSession.accessToken, authSession.isAuthenticated, setWalletBalanceCents]);

  const handleKeycloakSignIn = async () => {
    setIsProcessingOidc(true);
    setAuthError(null);
    try {
      await startKeycloakLogin(config, getRedirectUri(), onNavigate);
    } catch (error) {
      setAuthError(
        error instanceof Error
          ? error.message
          : "Unable to initiate Keycloak PKCE login."
      );
    } finally {
      setIsProcessingOidc(false);
    }
  };

  const handleSignOut = () => {
    const currentIdToken = idTokenHint;
    const isLocalSession =
      authProvider === "local" ||
      (typeof sessionStorage !== "undefined" &&
        sessionStorage.getItem("ESPACIO_AUTH_PROVIDER") === "local");

    clearPersistedAuthSession();
    if (typeof sessionStorage !== "undefined") {
      sessionStorage.removeItem("ESPACIO_AUTH_PROVIDER");
    }
    clearAuthSession();
    setIdTokenHint(null);

    if (isLocalSession && !currentIdToken) {
      return;
    }

    const logoutUrl = buildKeycloakLogoutUrl(
      config,
      getRedirectUri(),
      currentIdToken
    );
    if (onNavigate) {
      onNavigate(logoutUrl);
    } else if (
      typeof window !== "undefined" &&
      typeof navigator !== "undefined" &&
      !/jsdom/i.test(navigator.userAgent)
    ) {
      window.location.assign(logoutUrl);
    }
  };

  return (
    <section
      data-testid="auth-session-bar"
      className="esp-session-bar"
      style={{ flexDirection: "column", alignItems: "stretch" }}
    >
      <div
        style={{
          display: "flex",
          justifyContent: "space-between",
          alignItems: "center",
          flexWrap: "wrap",
          gap: "0.75rem",
        }}
      >
        <div className="esp-session-bar__meta">
          <span className="esp-session-bar__user">
            <UserIcon width={16} height={16} />
            <span>
              {authSession.isAuthenticated
                ? `${authSession.displayName ?? "User"} (${authSession.role ?? "OIDC"})`
                : "Invitado (Catálogo público)"}
            </span>
          </span>
          {authSession.isAuthenticated && authSession.role && (
            <span className="esp-role-chip">{authProvider === "local" ? "Cuenta local" : config.keycloakRealm}</span>
          )}
          {!authSession.isAuthenticated && (
            <span>Sesión local o SSO Keycloak</span>
          )}
          {authSession.isAuthenticated && walletBalanceCents !== null && (
            <span
              key={walletPulseKey}
              data-testid="wallet-balance-pill"
              className={`esp-wallet-pill esp-tabular ${walletPulseKey > 0 ? "esp-wallet-pill--pulse" : ""}`}
            >
              <WalletIcon width={14} height={14} />
              <span>Saldo: {formatUsd(walletBalanceCents)}</span>
            </span>
          )}
        </div>

        <div className="esp-session-bar__actions">
          {authSession.isAuthenticated ? (
            <button
              type="button"
              className="esp-btn esp-btn--danger-ghost esp-btn--sm"
              onClick={handleSignOut}
            >
              Sign Out
            </button>
          ) : (
            <>
              {onOpenAuth && (
                <button
                  type="button"
                  data-testid="open-auth-btn"
                  className="esp-btn esp-btn--primary esp-btn--sm"
                  onClick={onOpenAuth}
                >
                  Crear cuenta / Entrar
                </button>
              )}
              <button
                type="button"
                disabled={isProcessingOidc}
                className="esp-btn esp-btn--secondary esp-btn--sm"
                onClick={() => void handleKeycloakSignIn()}
              >
                {isProcessingOidc ? "Connecting..." : "Sign In with Keycloak"}
              </button>
            </>
          )}
        </div>
      </div>

      {authSession.lastAuthError && (
        <div
          role="alert"
          data-testid="auth-session-error"
          className="esp-alert esp-alert--danger"
          style={{ marginTop: "0.25rem" }}
        >
          <span>{authSession.lastAuthError}</span>
          <button
            type="button"
            className="esp-btn esp-btn--danger-ghost esp-btn--sm"
            onClick={() => setAuthError(null)}
          >
            Dismiss
          </button>
        </div>
      )}
    </section>
  );
}
