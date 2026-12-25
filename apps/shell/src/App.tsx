import React, { Suspense, lazy, useMemo } from "react";
import { NavLink, Navigate, Route, Routes, useNavigate } from "react-router-dom";
import { HttpWorkspaceRepository } from "./adapters/HttpWorkspaceRepository";
import { AuthSessionBar } from "./components/AuthSessionBar";
import {
  ActivityIcon,
  BrandMarkIcon,
  BuildingIcon,
  CalendarIcon,
  RulerIcon,
  UserIcon,
} from "./components/Icons";
import { NetworkSyncBanner } from "./components/NetworkSyncBanner";
import { RemoteErrorBoundary } from "./components/RemoteErrorBoundary";
import { HttpCatalogRepository } from "./adapters/HttpCatalogRepository";
import { HttpVisitSchedulingRepository } from "./adapters/HttpVisitSchedulingRepository";
import { resolveGatewayConfig } from "./config/gatewayConfig";
import { usePropertyCatalog } from "./hooks/usePropertyCatalog";
import type { CatalogRepository } from "./ports/CatalogRepository";
import type { VisitSchedulingRepository } from "./ports/VisitSchedulingRepository";
import type { WorkspaceRepository } from "./ports/WorkspaceRepository";
import { useAuthSession } from "./stores/useShellStore";
import { AuthView } from "./views/AuthView";
import { Phase2FormsView } from "./views/Phase2FormsView";
import { PropertyCatalogView } from "./views/PropertyCatalogView";
import { VisitSchedulingView } from "./views/VisitSchedulingView";
import { WorkspaceOverviewView } from "./views/WorkspaceOverviewView";

const CatalogRoutes = lazy(() => import("mf_catalog/CatalogRoutes"));
const defaultWorkspaceRepository = new HttpWorkspaceRepository();
const defaultCatalogRepository = new HttpCatalogRepository();
const defaultVisitSchedulingRepository = new HttpVisitSchedulingRepository();

export interface AppProps {
  workspaceRepository?: WorkspaceRepository;
  catalogRepository?: CatalogRepository;
  visitSchedulingRepository?: VisitSchedulingRepository;
}

const navLinkClass = ({ isActive }: { isActive: boolean }) =>
  `esp-nav__link${isActive ? " is-active" : ""}`;

export function App({
  workspaceRepository = defaultWorkspaceRepository,
  catalogRepository = defaultCatalogRepository,
  visitSchedulingRepository = defaultVisitSchedulingRepository,
}: AppProps = {}) {
  const navigate = useNavigate();
  const catalog = usePropertyCatalog(catalogRepository);
  const authSession = useAuthSession();
  const gatewayConfig = useMemo(() => resolveGatewayConfig(), []);

  const livePropertyOptions = catalog.items.map((item) => ({
    id: item.propertyId,
    label: item.title
      ? `${item.title} (${item.propertyId.slice(0, 8)}...)`
      : item.propertyId,
  }));
  const propertyOptions = livePropertyOptions.length > 0 ? livePropertyOptions : undefined;

  return (
    <div className="esp-shell">
      <header className="esp-topbar">
        <div className="esp-topbar__inner">
          <NavLink to="/catalog" className="esp-brand">
            <span className="esp-brand__mark">
              <BrandMarkIcon />
            </span>
            <span className="esp-brand__text">
              <span className="esp-brand__title">ESPACIO</span>
              <span className="esp-brand__sub">
                React {React.version} · Visitas Verificadas
              </span>
            </span>
          </NavLink>

          <nav aria-label="Main navigation" className="esp-nav">
            <NavLink to="/catalog" className={navLinkClass}>
              <BuildingIcon width={15} height={15} />
              <span>Catalog</span>
            </NavLink>
            <NavLink to="/visits" className={navLinkClass}>
              <CalendarIcon width={15} height={15} />
              <span>Schedule Visit</span>
            </NavLink>
            <NavLink to="/space-fit" className={navLinkClass}>
              <RulerIcon width={15} height={15} />
              <span>Space-Fit</span>
            </NavLink>
            <NavLink to="/workspace" className={navLinkClass}>
              <ActivityIcon width={15} height={15} />
              <span>Workspace</span>
            </NavLink>
            <NavLink to="/auth" className={navLinkClass}>
              <UserIcon width={15} height={15} />
              <span>Acceso</span>
            </NavLink>
          </nav>
        </div>
      </header>

      <main className="esp-main">
        <NetworkSyncBanner />
        <AuthSessionBar onOpenAuth={() => navigate("/auth")} />

        <Routes>
          <Route path="/" element={<Navigate to="/catalog" replace />} />
          <Route path="/auth" element={<AuthView />} />
          <Route
            path="/visits"
            element={
              <VisitSchedulingView
                repository={visitSchedulingRepository}
                properties={propertyOptions}
              />
            }
          />
          <Route
            path="/space-fit"
            element={<Phase2FormsView showLegacyVisitBooking={false} />}
          />
          <Route
            path="/workspace"
            element={<WorkspaceOverviewView repository={workspaceRepository} />}
          />
          <Route
            path="/catalog/*"
            element={
              <RemoteErrorBoundary
                remoteName="mf_catalog"
                fallback={
                  <PropertyCatalogView
                    repository={catalogRepository}
                    onScheduleVisit={() => navigate("/visits")}
                  />
                }
              >
                <Suspense fallback={<div className="esp-surface">Loading Catalog remote...</div>}>
                  <CatalogRoutes
                    apiBaseUrl={gatewayConfig.gatewayBaseUrl}
                    accessToken={authSession.accessToken}
                    selectedPropertyId={catalog.selectedPropertyId}
                    onSelectProperty={catalog.setSelectedPropertyId}
                  />
                </Suspense>
              </RemoteErrorBoundary>
            }
          />
          <Route path="*" element={<Navigate to="/catalog" replace />} />
        </Routes>
      </main>
    </div>
  );
}

export default App;
