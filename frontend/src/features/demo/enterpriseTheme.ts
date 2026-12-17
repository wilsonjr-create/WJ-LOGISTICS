export type EnterpriseTheme = 'light' | 'dark';

const storageKey = 'wj-logistics:enterprise-theme';

export function readEnterpriseTheme(): EnterpriseTheme {
  try {
    return window.localStorage.getItem(storageKey) === 'dark' ? 'dark' : 'light';
  } catch {
    return 'light';
  }
}

export function saveEnterpriseTheme(theme: EnterpriseTheme): void {
  try {
    window.localStorage.setItem(storageKey, theme);
  } catch {
    // The currently selected theme remains usable when storage is unavailable.
  }
}
