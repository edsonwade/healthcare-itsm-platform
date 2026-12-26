import type { Config } from 'tailwindcss';
import animate from 'tailwindcss-animate';

/** Token color with Tailwind opacity support (tokens are RGB triplets, see globals.css). */
const token = (name: string): string => `rgb(var(--${name}) / <alpha-value>)`;

const config: Config = {
  // Themes are switched by [data-theme] tokens (ADR-018); components never branch on theme.
  darkMode: ['selector', '[data-theme="night"]'],
  content: ['./index.html', './src/**/*.{ts,tsx}'],
  theme: {
    extend: {
      colors: {
        border: token('border'),
        input: token('input'),
        ring: token('ring'),
        brand: token('brand'),
        sidebar: token('sidebar'),
        background: token('background'),
        foreground: token('foreground'),
        primary: {
          DEFAULT: token('primary'),
          foreground: token('primary-foreground'),
        },
        secondary: {
          DEFAULT: token('secondary'),
          foreground: token('secondary-foreground'),
        },
        destructive: {
          DEFAULT: token('destructive'),
          foreground: token('destructive-foreground'),
        },
        muted: {
          DEFAULT: token('muted'),
          foreground: token('muted-foreground'),
        },
        accent: {
          DEFAULT: token('accent'),
          foreground: token('accent-foreground'),
        },
        card: {
          DEFAULT: token('card'),
          foreground: token('card-foreground'),
        },
        priority: {
          p1: token('priority-p1'),
          p2: token('priority-p2'),
          p3: token('priority-p3'),
          p4: token('priority-p4'),
          p5: token('priority-p5'),
        },
        sla: {
          within: token('sla-within'),
          approaching: token('sla-approaching'),
          critical: token('sla-critical'),
          breached: token('sla-breached'),
          muted: token('sla-muted'),
        },
      },
      borderRadius: {
        xl: 'var(--radius)',
        lg: 'calc(var(--radius) - 4px)',
        md: 'calc(var(--radius) - 6px)',
        sm: 'calc(var(--radius) - 10px)',
      },
      // The owner's choice (2026-12-26): Inter for text and headings, self-hosted (main.tsx). Compact scale (owner 2026-12-26: text was too large): 14 px body,
      // 12 px smallest.
      fontFamily: {
        sans: ['Inter', 'ui-sans-serif', 'system-ui', 'sans-serif'],
        display: ['Inter', 'ui-sans-serif', 'system-ui', 'sans-serif'],
        mono: ['Inter', 'ui-sans-serif', 'system-ui', 'sans-serif'],
      },
      fontSize: {
        xs: ['0.75rem', { lineHeight: '1.5' }],
        sm: ['0.8125rem', { lineHeight: '1.55' }],
        base: ['0.875rem', { lineHeight: '1.6' }],
        lg: ['1rem', { lineHeight: '1.5' }],
        xl: ['1.0625rem', { lineHeight: '1.4' }],
        '2xl': ['1.25rem', { lineHeight: '1.35' }],
        '3xl': ['1.375rem', { lineHeight: '1.3' }],
        '4xl': ['1.75rem', { lineHeight: '1.2' }],
        '5xl': ['2.125rem', { lineHeight: '1.15' }],
      },
      keyframes: {
        // Only the SLA critical state may pulse (enterprise-ui-ux skill).
        'sla-pulse': {
          '0%, 100%': { boxShadow: '0 0 0 0 rgb(var(--sla-critical) / 0.55)' },
          '50%': { boxShadow: '0 0 0 3px rgb(var(--sla-critical) / 0)' },
        },
      },
      animation: {
        'sla-pulse': 'sla-pulse 2s ease-in-out infinite',
      },
    },
  },
  plugins: [animate],
};

export default config;
