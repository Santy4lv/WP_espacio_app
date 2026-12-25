import { defineConfig, loadEnv } from "vite";
import react from "@vitejs/plugin-react";
import { federation } from "@module-federation/vite";

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, ".", "");
  const catalogEntry =
    env.VITE_MF_CATALOG_URL || "http://localhost:5001/remoteEntry.js";

  return {
    plugins: [
      react(),
      federation({
        name: "shell",
        remotes: {
          mf_catalog: {
            type: "module",
            name: "mf_catalog",
            entry: catalogEntry,
            entryGlobalName: "mf_catalog",
            shareScope: "default",
          },
        },
        shared: {
          react: {
            singleton: true,
            requiredVersion: "^19.0.0",
            strictVersion: true,
          },
          "react-dom": {
            singleton: true,
            requiredVersion: "^19.0.0",
            strictVersion: true,
          },
          "react-router-dom": {
            singleton: true,
            requiredVersion: "^7.0.0",
          },
        },
      }),
    ],
    resolve: {
      dedupe: ["react", "react-dom"],
    },
    server: {
      port: 5000,
      strictPort: true,
      proxy: {
        "/api": {
          target: env.VITE_DEV_PROXY_TARGET || "http://localhost:8080",
          changeOrigin: true,
          configure: (proxy) => {
            proxy.on("proxyReq", (proxyReq, req) => {
              if (req.headers.origin) {
                proxyReq.removeHeader("origin");
              }
            });
          },
        },
        "/actuator": {
          target: env.VITE_DEV_PROXY_TARGET || "http://localhost:8080",
          changeOrigin: true,
        },
      },
    },
    preview: {
      port: 5000,
      strictPort: true,
    },
    build: {
      target: "esnext",
    },
  };
});
