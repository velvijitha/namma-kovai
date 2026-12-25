/// <reference types="vitest/config" />
import tailwindcss from "@tailwindcss/vite";
import react from "@vitejs/plugin-react";
import { defineConfig, type Plugin } from "vite";

// The website runs on http://localhost:5173 and passes /api and /media on to the
// backend on port 8080. For the browser it is all one site, so the login cookie
// (SameSite=Strict) works without any CORS settings.
const backend = "http://127.0.0.1:8080";

/**
 * Content Security Policy: the browser runs and loads only files from our own address. If somebody
 * ever managed to put a script into a review or a place, the browser would refuse to start it.
 * Only in the finished build, because Vite's development server needs inline scripts.
 */
const contentSecurityPolicy: Plugin = {
  name: "content-security-policy",
  apply: "build",
  transformIndexHtml: () => [{
    tag: "meta",
    attrs: {
      "http-equiv": "Content-Security-Policy",
      content: "default-src 'self'; object-src 'none'; base-uri 'none'; form-action 'self'",
    },
    injectTo: "head-prepend",
  }],
};

export default defineConfig({
  plugins: [react(), tailwindcss(), contentSecurityPolicy],
  server: {
    port: 5173,
    strictPort: true,
    proxy: {
      "/api": backend,
      "/media": backend,
    },
  },
  test: {
    environment: "jsdom",
    globals: true,
    setupFiles: ["./src/test/setup.ts"],
    // "npm run coverage" shows which lines no test runs. Files without any test count too.
    coverage: { include: ["src/**/*.{ts,tsx}"], exclude: ["src/**/*.test.*", "src/test/**"], reporter: ["text-summary", "html"] },
  },
});
