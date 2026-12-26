import { Button } from '@/components/ui/button';
import { setLanguage, useLanguage } from '@/lib/i18n';

/** Switches between Portuguese and English; the button shows the language it changes to. */
export function LanguageToggle() {
  const next = useLanguage() === 'pt' ? 'en' : 'pt';
  return (
    <Button
      variant="ghost"
      size="sm"
      lang={next}
      aria-label={next === 'pt' ? 'Mudar para português' : 'Switch to English'}
      onClick={() => setLanguage(next)}
    >
      {next.toUpperCase()}
    </Button>
  );
}
