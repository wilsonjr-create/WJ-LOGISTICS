import type { Language } from './content';

export const LANGUAGE_KEY = 'wj-logistics-language-v1';

export function isLanguage(value: unknown): value is Language {
  return value === 'en' || value === 'pt' || value === 'es';
}

export function readLanguage(): Language {
  try {
    const value = globalThis.localStorage.getItem(LANGUAGE_KEY);
    return isLanguage(value) ? value : 'en';
  } catch {
    return 'en';
  }
}

export function saveLanguage(language: Language): void {
  try {
    globalThis.localStorage.setItem(LANGUAGE_KEY, language);
  } catch {
    // Language preferences must not prevent navigation.
  }
}
