import path from "node:path";
import { fileURLToPath } from "node:url";
import react from "@vitejs/plugin-react";
import sirv from "sirv";
import { defineConfig, type Plugin } from "vite";

const root = path.dirname(fileURLToPath(import.meta.url));

function knowledgeBase(): Plugin {
  const serve = sirv(path.resolve(root, "../kb"), { dev: true, etag: true });
  return {
    name: "knowledge-base",
    configureServer(server) {
      server.middlewares.use("/kb", serve);
    },
  };
}

export default defineConfig({
  plugins: [react(), knowledgeBase()],
  server: {
    port: 3000,
    proxy: {
      "/api": {
        target: "http://127.0.0.1:8080",
        changeOrigin: false,
      },
    },
  },
});
