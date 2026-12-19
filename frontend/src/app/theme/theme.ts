/*
 * Theme preference (ADR-018). Without a stored choice no `data-theme` is set and the CSS follows
 * `prefers-color-scheme`; the top-bar toggle stores an explicit choice in localStorage (a UI
 * preference, not a credential) and sets `<html data-theme>`.
 */

export type Theme = 'day' | 'night';

export const THEME_STORAGE_KEY = 'pitscc.theme';

export function readStoredTheme(): Theme | null {
  try {
    const value = window.localStorage.getItem(THEME_STORAGE_KEY);
    return value === 'day' || value === 'night' ? value : null;
  } catch {
    return null; // storage disabled: fall back to the OS preference
  }
}

export function systemTheme(): Theme {
  return typeof window.matchMedia === 'function' &&
    window.matchMedia('(prefers-color-scheme: dark)').matches
    ? 'night'
    : 'day';
}

/** Theme currently in effect: explicit choice, else the OS preference. */
export function effectiveTheme(): Theme {
  return readStoredTheme() ?? systemTheme();
}

export function applyTheme(theme: Theme | null): void {
  const root = document.documentElement;
  if (theme === null) {
    delete root.dataset.theme;
  } else {
    root.dataset.theme = theme;
  }
}

export function storeTheme(theme: Theme): void {
  try {
    window.localStorage.setItem(THEME_STORAGE_KEY, theme);
  } catch {
    // storage disabled: the choice lasts for this page only
  }
  applyTheme(theme);
}
