const storageKey = 'wj-logistics-demo-history-filters-v1';
const dateInputValue = /^(?:\d{4,}-\d{2}-\d{2})?$/;

export interface DemoHistoryFilters {
  search: string;
  arrivalStart: string;
  arrivalEnd: string;
  newestFirst: boolean;
}

const defaultFilters: DemoHistoryFilters = {
  search: '',
  arrivalStart: '',
  arrivalEnd: '',
  newestFirst: true,
};

export function readDemoHistoryFilters(workspaceId: string): DemoHistoryFilters {
  try {
    const stored = JSON.parse(sessionStorage.getItem(storageKey) ?? 'null') as {
      workspaceId?: unknown;
      search?: unknown;
      arrivalStart?: unknown;
      arrivalEnd?: unknown;
      newestFirst?: unknown;
    } | null;
    if (stored?.workspaceId === workspaceId) {
      const { search, arrivalStart, arrivalEnd, newestFirst } = stored;
      if (
        typeof search === 'string' &&
        typeof arrivalStart === 'string' &&
        dateInputValue.test(arrivalStart) &&
        typeof arrivalEnd === 'string' &&
        dateInputValue.test(arrivalEnd) &&
        typeof newestFirst === 'boolean'
      ) {
        return { search, arrivalStart, arrivalEnd, newestFirst };
      }
    }
  } catch {
    // The history supports filtering when browser storage is unavailable.
  }
  return defaultFilters;
}

export function writeDemoHistoryFilters(workspaceId: string, filters: DemoHistoryFilters) {
  try {
    sessionStorage.setItem(storageKey, JSON.stringify({ workspaceId, ...filters }));
  } catch {
    // Keep the selected filters in the open page.
  }
}

export function clearDemoHistoryFilters() {
  try {
    sessionStorage.removeItem(storageKey);
  } catch {
    // A later workspace cannot restore another visitor's filters.
  }
}
