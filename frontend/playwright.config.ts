import { defineConfig, devices } from '@playwright/test';

// Browsers live in node_modules (installed with PLAYWRIGHT_BROWSERS_PATH=0), never in the user
// profile. Firefox only (AGENTS.md rule 13, GOV-014).
process.env.PLAYWRIGHT_BROWSERS_PATH = '0';

export default defineConfig({
  testDir: './tests/e2e',
  outputDir: './node_modules/.cache/playwright/results',
  fullyParallel: false,
  workers: 1,
  reporter: 'list',
  use: {
    baseURL: 'http://localhost:5173',
    trace: 'retain-on-failure',
  },
  projects: [{ name: 'firefox', use: { ...devices['Desktop Firefox'] } }],
  webServer: [
    {
      command: 'node tests/e2e/mock-api.mjs',
      url: 'http://127.0.0.1:8080/api/v1/auth/refresh',
      reuseExistingServer: false,
    },
    {
      // The built app (vite preview reuses server.proxy for /api): no on-demand compilation.
      command: 'npx vite build && npx vite preview --port 5173 --strictPort',
      url: 'http://localhost:5173',
      reuseExistingServer: false,
      timeout: 180_000,
    },
  ],
});
