import { fileURLToPath, URL } from 'node:url';
import react from '@vitejs/plugin-react';
import { defineConfig } from 'vitest/config';

export default defineConfig({
  plugins: [react()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  build: {
    rollupOptions: {
      onwarn(warning, warn) {
        // Comments inside zod that Rollup cannot read: it drops them, nothing changes. Only for
        // libraries; the same warning in our own code still shows.
        if (warning.code === 'INVALID_ANNOTATION' && warning.id?.includes('node_modules')) return;
        warn(warning);
      },
    },
  },
  server: {
    port: 5173,
    proxy: {
      // Same-origin API in development: forward to the local Spring Boot backend.
      '/api': 'http://localhost:8080',
    },
  },
  test: {
    globals: true,
    environment: 'jsdom',
    // The axe checks of whole pages take up to 5 s with every test file running at once, right at
    // Vitest's default limit: they failed or passed by the load of the machine.
    testTimeout: 15_000,
    // Newer Node versions have their own localStorage and warn about it; tests use jsdom's.
    execArgv: process.allowedNodeEnvironmentFlags.has('--experimental-webstorage')
      ? ['--no-experimental-webstorage']
      : [],
    setupFiles: ['./src/test/setup.ts'],
    css: false,
    // Playwright E2E specs run with `npx playwright test`, not Vitest.
    exclude: ['**/node_modules/**', 'tests/e2e/**'],
  },
});
