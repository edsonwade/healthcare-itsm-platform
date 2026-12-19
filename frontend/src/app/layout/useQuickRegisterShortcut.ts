import { useEffect } from 'react';
import { useNavigate } from 'react-router';
import { QUICK_REGISTER_KEY, QUICK_REGISTER_PATH } from './navigation';

function isTypingTarget(target: EventTarget | null): boolean {
  if (!(target instanceof HTMLElement)) return false;
  if (target.isContentEditable) return true;
  return ['INPUT', 'TEXTAREA', 'SELECT'].includes(target.tagName);
}

/** Pressing "N" (outside text fields, without modifiers) opens Quick register. */
export function useQuickRegisterShortcut(): void {
  const navigate = useNavigate();
  useEffect(() => {
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.defaultPrevented || event.repeat) return;
      if (event.ctrlKey || event.metaKey || event.altKey) return;
      if (event.key.toLowerCase() !== QUICK_REGISTER_KEY) return;
      if (isTypingTarget(event.target)) return;
      event.preventDefault();
      void navigate(QUICK_REGISTER_PATH);
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [navigate]);
}
