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
        lg: 'calc(var(--radius) - 8px)',
        md: 'calc(var(--radius) - 12px)',
        sm: 'calc(var(--radius) - 14px)',
      },
      // Self-hosted WOFF2 files are not bundled yet (owner decision 2026-12-19): the stacks
      // fall back to system fonts until a later task adds them.
      fontFamily: {
        sans: ['Inter', 'ui-sans-serif', 'system-ui', 'sans-serif'],
        display: ['Jost', 'Inter', 'ui-sans-serif', 'system-ui', 'sans-serif'],
        mono: ['"JetBrains Mono"', 'ui-monospace', 'SFMono-Regular', 'Consolas', 'monospace'],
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
