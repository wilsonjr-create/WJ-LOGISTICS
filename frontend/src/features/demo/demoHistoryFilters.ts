const storageKey = 'wj-logistics-demo-history-filters-v1';
const dateInputValue = /^(?:\d{4,}-\d{2}-\d{2})?$/;

export interface DemoHistoryFilters {
  search: string;
  arrivalStart: string;
  arrivalEnd: string;
  newestFirst: boolean;
  panelExpanded: boolean;
}

const defaultFilters: DemoHistoryFilters = {
  search: '',
  arrivalStart: '',
  arrivalEnd: '',
  newestFirst: true,
  panelExpanded: true,
};

function formatDateInput(date: Date) {
  const year = String(date.getFullYear()).padStart(4, '0');
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return `${year}-${month}-${day}`;
}

export function getDemoArrivalPeriod(days: number, today = new Date()) {
  const start = new Date(today);
  start.setDate(today.getDate() - (days - 1));
  return { arrivalStart: formatDateInput(start), arrivalEnd: formatDateInput(today) };
}

export function readDemoHistoryFilters(workspaceId: string): DemoHistoryFilters {
  try {
    const stored = JSON.parse(sessionStorage.getItem(storageKey) ?? 'null') as {
      workspaceId?: unknown;
      search?: unknown;
      arrivalStart?: unknown;
      arrivalEnd?: unknown;
      newestFirst?: unknown;
      panelExpanded?: unknown;
    } | null;
    if (stored?.workspaceId === workspaceId) {
      const { search, arrivalStart, arrivalEnd, newestFirst, panelExpanded } = stored;
      if (
        typeof search === 'string' &&
        typeof arrivalStart === 'string' &&
        dateInputValue.test(arrivalStart) &&
        typeof arrivalEnd === 'string' &&
        dateInputValue.test(arrivalEnd) &&
        typeof newestFirst === 'boolean'
      ) {
        return {
          search,
          arrivalStart,
          arrivalEnd,
          newestFirst,
          panelExpanded:
            typeof panelExpanded === 'boolean' ? panelExpanded : defaultFilters.panelExpanded,
        };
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
