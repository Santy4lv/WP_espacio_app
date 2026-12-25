import { usePropertyCatalog } from "../hooks/usePropertyCatalog";
import type { CatalogRepository } from "../ports/CatalogRepository";
import { ArrowRightIcon, BuildingIcon } from "../components/Icons";

interface PropertyCatalogViewProps {
  repository: CatalogRepository;
  onScheduleVisit?: (propertyId: string) => void;
}

/**
 * Live Property Catalog section consuming Spring Cloud Gateway (/api/v1/properties)
 * via TanStack Query and storing filter/selection UI state in Zustand.
 */
export function PropertyCatalogView({ repository, onScheduleVisit }: PropertyCatalogViewProps) {
  const {
    items,
    totalElements,
    isLoading,
    isError,
    errorMessage,
    searchQuery,
    selectedPropertyId,
    setSearchQuery,
    setSelectedPropertyId,
    refresh,
  } = usePropertyCatalog(repository);

  return (
    <section data-testid="property-catalog-view" className="esp-view-enter" style={{ marginBottom: "1.5rem" }}>
      <div className="esp-page-header">
        <div>
          <h2 className="esp-page-title">Espacios disponibles</h2>
          <p className="esp-page-subtitle">
            Explora propiedades verificadas, evalúa sus dimensiones con Space-Fit y agenda tu visita
            con garantía digital Deuna.
          </p>
        </div>

        <div style={{ display: "flex", alignItems: "flex-end", gap: "0.6rem", flexWrap: "wrap" }}>
          <div className="esp-field" style={{ minWidth: "220px" }}>
            <label htmlFor="catalog-zone-filter" className="esp-label">
              Filtrar por zona
            </label>
            <input
              id="catalog-zone-filter"
              type="search"
              aria-label="Filter by zone"
              className="esp-input"
              placeholder="Ej. La Carolina, Cumbayá"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
            />
          </div>
          <button
            type="button"
            className="esp-btn esp-btn--secondary"
            onClick={() => void refresh()}
          >
            Actualizar
          </button>
        </div>
      </div>

      {isLoading && (
        <div className="esp-surface" aria-busy="true" style={{ color: "var(--esp-muted)" }}>
          Consultando propiedades disponibles desde la API...
        </div>
      )}

      {isError && (
        <div role="alert" className="esp-alert esp-alert--danger">
          <span>
            <strong>Catálogo no disponible:</strong> {errorMessage}
          </span>
          <button
            type="button"
            className="esp-btn esp-btn--danger-ghost esp-btn--sm"
            onClick={() => void refresh()}
          >
            Reintentar
          </button>
        </div>
      )}

      {!isLoading && !isError && items.length === 0 && (
        <div className="esp-surface" style={{ textAlign: "center", padding: "2.25rem 1.5rem" }}>
          <BuildingIcon width={28} height={28} style={{ color: "var(--esp-subtle)", marginBottom: "0.5rem" }} />
          <p style={{ margin: 0, color: "var(--esp-muted)" }}>
            No se encontraron propiedades para el filtro actual ({totalElements} en total).
          </p>
        </div>
      )}

      {!isLoading && !isError && items.length > 0 && (
        <div className="esp-catalog-grid">
          {items.map((item) => {
            const isSelected = selectedPropertyId === item.propertyId;
            return (
              <article
                key={item.propertyId}
                className={`esp-property-item ${isSelected ? "is-selected" : ""}`}
                onClick={() => setSelectedPropertyId(item.propertyId)}
                style={{ cursor: "pointer" }}
              >
                <div className="esp-property-item__inner">
                  <div
                    style={{
                      display: "flex",
                      justifyContent: "space-between",
                      alignItems: "flex-start",
                      gap: "0.75rem",
                    }}
                  >
                    <div
                      style={{
                        width: 40,
                        height: 40,
                        borderRadius: 10,
                        background: "var(--esp-primary-tint)",
                        color: "var(--esp-primary)",
                        display: "grid",
                        placeItems: "center",
                        flexShrink: 0,
                      }}
                    >
                      <BuildingIcon />
                    </div>
                    <span
                      className={`esp-status-chip ${
                        item.status === "AVAILABLE"
                          ? "esp-status-chip--success"
                          : "esp-status-chip--neutral"
                      }`}
                    >
                      {item.status === "AVAILABLE" ? "Disponible" : item.status}
                    </span>
                  </div>

                  <div>
                    <h3 style={{ margin: 0, fontSize: "1.05rem", color: "var(--esp-nav)", lineHeight: 1.3 }}>
                      {item.title ?? item.propertyId}
                    </h3>
                    <p style={{ margin: "0.25rem 0 0", fontSize: "0.86rem", color: "var(--esp-muted)" }}>
                      {item.zone ?? "Quito, Ecuador"}
                    </p>
                  </div>

                  <div
                    style={{
                      marginTop: "auto",
                      paddingTop: "0.85rem",
                      borderTop: "1px solid var(--esp-border)",
                      display: "flex",
                      justifyContent: "space-between",
                      alignItems: "center",
                      gap: "0.75rem",
                    }}
                  >
                    {typeof item.monthlyRent === "number" ? (
                      <div className="esp-property-price esp-tabular">
                        ${item.monthlyRent.toLocaleString("en-US")}
                        <small>/mes</small>
                      </div>
                    ) : (
                      <span style={{ color: "var(--esp-subtle)", fontSize: "0.82rem" }}>Consultar tarifa</span>
                    )}

                    <button
                      type="button"
                      className="esp-btn esp-btn--primary esp-btn--sm"
                      onClick={(e) => {
                        e.stopPropagation();
                        setSelectedPropertyId(item.propertyId);
                        onScheduleVisit?.(item.propertyId);
                      }}
                    >
                      <span>Agendar</span>
                      <ArrowRightIcon width={15} height={15} />
                    </button>
                  </div>
                </div>
              </article>
            );
          })}
        </div>
      )}
    </section>
  );
}
