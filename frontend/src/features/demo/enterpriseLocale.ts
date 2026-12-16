import type { Language } from '../institutional/content';

export const madridTimeZone = 'Europe/Madrid';
export const enterpriseLocale = (language: Language) =>
  ({
    en: 'en-GB',
    pt: 'pt-BR',
    es: 'es-ES',
  })[language];

export const enterpriseLanguages = [
  { code: 'pt', short: 'PT', label: 'Português' },
  { code: 'en', short: 'EN', label: 'English' },
  { code: 'es', short: 'ES', label: 'Español' },
] as const satisfies readonly { code: Language; short: string; label: string }[];
