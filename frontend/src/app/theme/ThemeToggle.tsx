import { Moon, Sun } from 'lucide-react';
import { useState } from 'react';
import { Button } from '@/components/ui/button';
import { useT } from '@/lib/i18n';
import { effectiveTheme, storeTheme, type Theme } from './theme';

/** Top-bar toggle between day and night themes; the choice is remembered. */
export function ThemeToggle() {
  const [theme, setTheme] = useState<Theme>(effectiveTheme);
  const next: Theme = theme === 'night' ? 'day' : 'night';
  const Icon = theme === 'night' ? Sun : Moon;
  const t = useT();

  return (
    <Button
      variant="ghost"
      size="sm"
      aria-label={t(`Switch to ${next} theme`)}
      onClick={() => {
        storeTheme(next);
        setTheme(next);
      }}
    >
      <Icon aria-hidden="true" className="size-4" />
    </Button>
  );
}
