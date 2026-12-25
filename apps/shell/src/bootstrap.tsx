import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { BrowserRouter } from "react-router-dom";
import "@espacio/ui/tokens.css";
import "@espacio/ui/espacio-tokens.css";
import "./styles/espacio-shell.css";
import App from "./App";
import { AppStateProvider } from "./state/AppStateProvider";

createRoot(document.getElementById("root")!).render(
  <StrictMode>
    <AppStateProvider>
      <BrowserRouter>
        <App />
      </BrowserRouter>
    </AppStateProvider>
  </StrictMode>
);
