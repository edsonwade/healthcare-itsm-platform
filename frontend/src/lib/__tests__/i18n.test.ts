import { afterEach, describe, expect, it } from 'vitest';
import {
  currentLanguage,
  LANGUAGE_STORAGE_KEY,
  resetLanguage,
  setLanguage,
  translate,
} from '../i18n';

describe('i18n', () => {
  afterEach(resetLanguage);

  it('follows the browser until a choice is made, then remembers it', () => {
    expect(currentLanguage()).toBe('en');
    setLanguage('pt');
    expect(currentLanguage()).toBe('pt');
    expect(window.localStorage.getItem(LANGUAGE_STORAGE_KEY)).toBe('pt');
  });

  it('translates to Portuguese and leaves unknown texts in English', () => {
    expect(translate('Sign in', 'pt')).toBe('Entrar');
    expect(translate('Sign in', 'en')).toBe('Sign in');
    expect(translate('Not translated yet', 'pt')).toBe('Not translated yet');
  });
});
