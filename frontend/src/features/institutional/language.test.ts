import { afterEach, describe, expect, it, vi } from 'vitest';
import { isLanguage, LANGUAGE_KEY, readLanguage, saveLanguage } from './language';

afterEach(() => {
  vi.restoreAllMocks();
  localStorage.clear();
});

describe('institutional language preferences', () => {
  it.each(['en', 'pt', 'es'] as const)('persists %s', (language) => {
    saveLanguage(language);
    expect(readLanguage()).toBe(language);
  });

  it.each(['fr', 'de', '', null, undefined, 42])('rejects unsupported language %s', (value) => {
    expect(isLanguage(value)).toBe(false);
  });

  it('uses English when no preference exists', () => {
    expect(readLanguage()).toBe('en');
  });

  it('uses English when the stored preference is invalid', () => {
    localStorage.setItem(LANGUAGE_KEY, 'unsupported');
    expect(readLanguage()).toBe('en');
  });

  it('falls back when storage cannot be read', () => {
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('Storage unavailable');
    });
    expect(readLanguage()).toBe('en');
  });

  it('does not interrupt navigation when storage cannot be written', () => {
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('Storage unavailable');
    });
    expect(() => saveLanguage('pt')).not.toThrow();
  });
});
