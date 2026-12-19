// @vitest-environment node
// (no DOM needed; also, the test config sets `css: false`, which empties `?raw` CSS imports)
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { describe, expect, it } from 'vitest';

const css = readFileSync(fileURLToPath(new URL('../globals.css', import.meta.url)), 'utf8').replace(
  /\r\n/g,
  '\n',
);

/*
 * Contrast gate for the design tokens (ADR-018, WCAG 2.1 AA): text >= 4.5:1, UI >= 3:1,
 * in the day and night themes. jsdom does not apply CSS, so axe cannot measure color
 * contrast in component tests; this test computes it directly from globals.css.
 */

type Rgb = readonly [number, number, number];
type Tokens = Map<string, string>;

function readBlock(selector: string): Tokens {
  const start = css.indexOf(selector);
  if (start < 0) throw new Error(`selector not found: ${selector}`);
  const open = css.indexOf('{', start);
  const close = css.indexOf('}', open);
  const tokens: Tokens = new Map();
  for (const match of css.slice(open + 1, close).matchAll(/--([a-z0-9-]+):\s*([^;]+);/g)) {
    const [, name, value] = match;
    if (name !== undefined && value !== undefined) tokens.set(name, value.trim());
  }
  return tokens;
}

function rgb(tokens: Tokens, name: string): Rgb {
  const value = tokens.get(name);
  if (value === undefined) throw new Error(`missing token --${name}`);
  const parts = value.split(/\s+/).map(Number);
  if (parts.length !== 3 || parts.some((p) => !Number.isInteger(p) || p < 0 || p > 255)) {
    throw new Error(`--${name} is not an RGB triplet: ${value}`);
  }
  return [parts[0] ?? 0, parts[1] ?? 0, parts[2] ?? 0];
}

function number(tokens: Tokens, name: string): number {
  const value = Number(tokens.get(name));
  if (Number.isNaN(value)) throw new Error(`--${name} is not a number`);
  return value;
}

/** Source-over compositing of `top` with opacity `alpha` on an opaque `bottom`. */
function blend(top: Rgb, alpha: number, bottom: Rgb): Rgb {
  return [0, 1, 2].map(
    (i) => (top[i] ?? 0) * alpha + (bottom[i] ?? 0) * (1 - alpha),
  ) as unknown as Rgb;
}

function luminance(color: Rgb): number {
  const [r, g, b] = color.map((channel) => {
    const c = channel / 255;
    return c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4;
  });
  return 0.2126 * (r ?? 0) + 0.7152 * (g ?? 0) + 0.0722 * (b ?? 0);
}

function contrast(a: Rgb, b: Rgb): number {
  const [hi, lo] = [luminance(a), luminance(b)].sort((x, y) => y - x);
  return ((hi ?? 0) + 0.05) / ((lo ?? 0) + 0.05);
}

const STATUS_TOKENS = [
  'priority-p1',
  'priority-p2',
  'priority-p3',
  'priority-p4',
  'priority-p5',
  'sla-within',
  'sla-approaching',
  'sla-critical',
  'sla-breached',
  'sla-muted',
];
/** Badge tint used by components/common badges (`bg-<token>/10`). */
const BADGE_TINT = 0.1;

const themes = {
  day: readBlock(":root,\n  [data-theme='day'],\n  .theme-sand {"),
  night: readBlock("[data-theme='night'] {"),
};

describe('design tokens', () => {
  it('keeps the OS-preference night block identical to [data-theme=night]', () => {
    const media = readBlock(":root:not([data-theme='day']) {");
    expect(Object.fromEntries(media)).toEqual(Object.fromEntries(themes.night));
  });

  it('defines the same token names in both themes', () => {
    expect([...themes.night.keys()].sort()).toEqual([...themes.day.keys()].sort());
  });

  describe.each(Object.entries(themes))('%s theme', (_theme, t) => {
    const background = rgb(t, 'background');
    const card = rgb(t, 'card');
    const glass = blend(card, number(t, 'glass-alpha'), background);
    const surfaces: [string, Rgb][] = [
      ['background', background],
      ['card', card],
      ['glass', glass],
    ];

    it.each(surfaces)('foreground and muted text reach 4.5:1 on %s', (_name, surface) => {
      expect(contrast(rgb(t, 'foreground'), surface)).toBeGreaterThanOrEqual(4.5);
      expect(contrast(rgb(t, 'muted-foreground'), surface)).toBeGreaterThanOrEqual(4.5);
    });

    it('muted text reaches 4.5:1 on the muted surface (skeleton, neutral badges)', () => {
      expect(contrast(rgb(t, 'muted-foreground'), rgb(t, 'muted'))).toBeGreaterThanOrEqual(4.5);
      expect(contrast(rgb(t, 'foreground'), rgb(t, 'muted'))).toBeGreaterThanOrEqual(4.5);
    });

    it.each(['primary', 'secondary', 'destructive'])('%s pill label reaches 4.5:1', (name) => {
      expect(contrast(rgb(t, `${name}-foreground`), rgb(t, name))).toBeGreaterThanOrEqual(4.5);
    });

    it.each(surfaces)('focus ring and input borders reach 3:1 on %s', (_name, surface) => {
      expect(contrast(rgb(t, 'ring'), surface)).toBeGreaterThanOrEqual(3);
      expect(contrast(rgb(t, 'input'), surface)).toBeGreaterThanOrEqual(3);
    });

    it.each(STATUS_TOKENS)('%s badge text reaches 4.5:1 on its tint over every surface', (name) => {
      const color = rgb(t, name);
      for (const [, surface] of surfaces) {
        expect(contrast(color, blend(color, BADGE_TINT, surface))).toBeGreaterThanOrEqual(4.5);
      }
    });
  });
});
