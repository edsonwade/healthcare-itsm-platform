import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { App } from '@/App';
import { applyTheme, readStoredTheme } from '@/app/theme/theme';
import '@/styles/globals.css';

// Apply a remembered theme before the first paint; without one the CSS follows the OS.
applyTheme(readStoredTheme());

const container = document.getElementById('root');
if (!container) {
  throw new Error('Root element #root not found');
}

createRoot(container).render(
  <StrictMode>
    <App />
  </StrictMode>,
);
