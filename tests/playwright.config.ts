// Playwright and its Firefox are the ones installed in frontend/: nothing is installed twice.
import { defineConfig, devices } from '../frontend/node_modules/@playwright/test';
import { HTTP_PORT } from './e2e/stack';

// Browsers live in node_modules, never in the user profile. Firefox only (AGENTS.md rule 13).
process.env.PLAYWRIGHT_BROWSERS_PATH = '0';

export default defineConfig({
  testDir: './e2e',
  outputDir: './results',
  globalSetup: './e2e/global-setup.ts',
  globalTeardown: './e2e/global-teardown.ts',
  workers: 1,
  reporter: [['list'], ['html', { outputFolder: './report', open: 'never' }]],
  use: { baseURL: `http://localhost:${HTTP_PORT}` },
  projects: [{ name: 'firefox', use: { ...devices['Desktop Firefox'] } }],
});
