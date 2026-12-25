import { type FormEvent, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  HttpAuthRepository,
  type AuthRepository,
  type LocalUserRole,
} from "../adapters/HttpAuthRepository";
import { HttpBillingRepository } from "../adapters/HttpBillingRepository";
import { persistAuthSession, startKeycloakLogin } from "../auth/keycloakOidc";
import { QrIcon, ShieldCheckIcon, WalletIcon } from "../components/Icons";
import { resolveGatewayConfig } from "../config/gatewayConfig";
import { useShellStore } from "../stores/useShellStore";

export interface AuthViewProps {
  repository?: AuthRepository;
  onSuccessRedirect?: () => void;
}

const defaultAuthRepository = new HttpAuthRepository();
const defaultBillingRepository = new HttpBillingRepository();

export function AuthView({
  repository = defaultAuthRepository,
  onSuccessRedirect,
}: AuthViewProps) {
  const navigate = useNavigate();
  const setAuthSession = useShellStore((s) => s.setAuthSession);
  const setWalletBalanceCents = useShellStore((s) => s.setWalletBalanceCents);

  const [mode, setMode] = useState<"register" | "login">("register");
  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [role, setRole] = useState<LocalUserRole>("TENANT");
  const [error, setError] = useState<string | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault();
    setError(null);

    const trimmedUser = username.trim().toLowerCase();
    if (trimmedUser.length < 3) {
      setError("El usuario debe tener al menos 3 caracteres.");
      return;
    }
    if (password.length < 6) {
      setError("La contraseña debe tener al menos 6 caracteres.");
      return;
    }

    setIsSubmitting(true);
    useShellStore.getState().setAuthError(null);
    try {
      const response =
        mode === "register"
          ? await repository.register({ username: trimmedUser, password, role })
          : await repository.login({ username: trimmedUser, password });

      const session = {
        isAuthenticated: true,
        userId: response.user.userId,
        displayName: response.user.username,
        role: `ROLE_${response.user.role}`,
        accessToken: response.accessToken,
        lastAuthError: null,
      };
      setAuthSession(session, "local");
      persistAuthSession(session, null);
      sessionStorage.setItem("ESPACIO_AUTH_PROVIDER", "local");

      try {
        const wallet = await defaultBillingRepository.getWallet();
        setWalletBalanceCents(wallet.balanceCents);
      } catch {
        // Wallet endpoint may be unavailable in pure frontend unit tests.
      }

      if (onSuccessRedirect) {
        onSuccessRedirect();
      } else {
        navigate("/catalog");
      }
    } catch (err) {
      setError(
        err instanceof Error
          ? err.message
          : "No se pudo completar la autenticación. Verifica tus datos."
      );
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleKeycloak = () => {
    const config = resolveGatewayConfig();
    const redirectUri = `${window.location.origin}/`;
    void startKeycloakLogin(config, redirectUri);
  };

  return (
    <section
      data-testid="auth-view"
      className="esp-view-enter esp-auth-layout"
      aria-label="Acceso ESPACIO"
    >
      <div className="esp-auth-copy">
        <div>
          <h2 className="esp-page-title">Acceso simple para visitas verificadas</h2>
          <p className="esp-page-subtitle">
            Crea tu cuenta solo con usuario y contraseña, sin correos ni verificaciones externas,
            para probar todo el flujo: catálogo, Space-Fit, garantía Deuna y check-in QR.
          </p>
        </div>

        <ul className="esp-auth-points">
          <li>
            <span className="esp-auth-icon">
              <ShieldCheckIcon />
            </span>
            <div>
              <strong>Registro en un paso</strong>
              <br />
              Credenciales protegidas con BCrypt y JWT firmado; compatible con Keycloak OIDC.
            </div>
          </li>
          <li>
            <span className="esp-auth-icon">
              <WalletIcon />
            </span>
            <div>
              <strong>Comisión única al recargar</strong>
              <br />
              Tarifa Deuna del 2% aplicada solo al ingresar dinero. Al volver a tu saldo ESPACIO
              la reutilización cuesta $0.00.
            </div>
          </li>
          <li>
            <span className="esp-auth-icon">
              <QrIcon />
            </span>
            <div>
              <strong>Pase QR bilateral</strong>
              <br />
              Confirmación verificada en sitio que libera tu garantía al instante hacia tu saldo.
            </div>
          </li>
        </ul>
      </div>

      <div className="esp-surface">
        <div className="esp-segmented" role="tablist" aria-label="Modo de acceso">
          <button
            type="button"
            role="tab"
            aria-selected={mode === "register"}
            className={`esp-segmented__btn ${mode === "register" ? "is-active" : ""}`}
            onClick={() => {
              setMode("register");
              setError(null);
            }}
          >
            Crear cuenta
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={mode === "login"}
            className={`esp-segmented__btn ${mode === "login" ? "is-active" : ""}`}
            onClick={() => {
              setMode("login");
              setError(null);
            }}
          >
            Iniciar sesión
          </button>
        </div>

        <form onSubmit={(e) => void handleSubmit(e)} className="esp-form" style={{ marginTop: "1.25rem" }} noValidate>
          <div className="esp-field">
            <label htmlFor="auth-username" className="esp-label">
              Usuario
            </label>
            <input
              id="auth-username"
              type="text"
              className="esp-input"
              autoComplete="username"
              placeholder="ej. santiago_ec"
              value={username}
              onChange={(e) => setUsername(e.target.value)}
            />
          </div>

          <div className="esp-field">
            <label htmlFor="auth-password" className="esp-label">
              Contraseña
            </label>
            <input
              id="auth-password"
              type="password"
              className="esp-input"
              autoComplete={mode === "register" ? "new-password" : "current-password"}
              placeholder="Mínimo 6 caracteres"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
            />
          </div>

          {mode === "register" && (
            <div className="esp-field">
              <span className="esp-label">Rol en la plataforma</span>
              <div className="esp-role-picker">
                <button
                  type="button"
                  className={`esp-role-option ${role === "TENANT" ? "is-active" : ""}`}
                  onClick={() => setRole("TENANT")}
                >
                  <strong>Inquilino</strong>
                  <span>Evalúa y agenda visitas</span>
                </button>
                <button
                  type="button"
                  className={`esp-role-option ${role === "LANDLORD" ? "is-active" : ""}`}
                  onClick={() => setRole("LANDLORD")}
                >
                  <strong>Propietario</strong>
                  <span>Publica y valida QR</span>
                </button>
              </div>
            </div>
          )}

          {error && (
            <div role="alert" data-testid="auth-form-error" className="esp-alert esp-alert--danger">
              <span>{error}</span>
            </div>
          )}

          <button
            type="submit"
            disabled={isSubmitting}
            className="esp-btn esp-btn--primary esp-btn--block"
            data-testid="auth-submit-btn"
          >
            {isSubmitting
              ? "Procesando..."
              : mode === "register"
              ? "Crear cuenta y entrar"
              : "Iniciar sesión"}
          </button>
        </form>

        <hr className="esp-divider" style={{ margin: "1.15rem 0" }} />

        <button
          type="button"
          className="esp-btn esp-btn--ghost esp-btn--block"
          onClick={handleKeycloak}
        >
          Continuar con Keycloak OIDC (Entorno QA)
        </button>
      </div>
    </section>
  );
}
