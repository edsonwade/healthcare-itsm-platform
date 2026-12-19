import { render, type RenderResult } from '@testing-library/react';
import axe from 'axe-core';
import type { ReactElement } from 'react';

export type Theme = 'day' | 'night';
export const THEMES: readonly Theme[] = ['day', 'night'];

/** Renders `ui` with `<html data-theme>` set, as the app shell will do. */
export function renderInTheme(ui: ReactElement, theme: Theme): RenderResult {
  document.documentElement.dataset.theme = theme;
  return render(ui);
}

/**
 * Runs axe-core on `container` and returns the violations, formatted for readable failures.
 *
 * - `region` is off: components are tested in isolation, outside the app's landmarks.
 * - `color-contrast` is off: jsdom applies no CSS (vitest `css: false`), so axe cannot measure
 *   it; contrast is gated from the tokens by src/styles/__tests__/tokens.test.ts.
 */
export async function axeViolations(container: Element): Promise<string[]> {
  const results = await axe.run(container, {
    rules: {
      region: { enabled: false },
      'color-contrast': { enabled: false },
    },
  });
  return results.violations.map(
    (v) => `${v.id}: ${v.help} (${v.nodes.map((n) => n.target.join(' ')).join(', ')})`,
  );
}
