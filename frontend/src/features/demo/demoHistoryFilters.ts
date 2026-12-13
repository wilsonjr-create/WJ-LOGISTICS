const storageKey = 'wj-logistics-demo-history-filters-v1';
const dateInputValue = /^(?:\d{4,}-\d{2}-\d{2})?$/;

export interface DemoHistoryCriteria {
  search: string;
  arrivalStart: string;
  arrivalEnd: string;
  newestFirst: boolean;
}

export interface DemoHistoryFilters extends DemoHistoryCriteria {
  panelExpanded: boolean;
  filtersBeforeReset?: DemoHistoryCriteria | undefined;
  canRedoReset?: true | undefined;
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

function readCriteria(value: unknown): DemoHistoryCriteria | undefined {
  if (!value || typeof value !== 'object') return undefined;
  const { search, arrivalStart, arrivalEnd, newestFirst } = value as Partial<
    Record<keyof DemoHistoryCriteria, unknown>
  >;
  if (
    typeof search !== 'string' ||
    typeof arrivalStart !== 'string' ||
    !dateInputValue.test(arrivalStart) ||
    typeof arrivalEnd !== 'string' ||
    !dateInputValue.test(arrivalEnd) ||
    typeof newestFirst !== 'boolean'
  ) {
    return undefined;
  }
  return { search, arrivalStart, arrivalEnd, newestFirst };
}

export function readDemoHistoryFilters(workspaceId: string): DemoHistoryFilters {
  try {
    const stored = JSON.parse(sessionStorage.getItem(storageKey) ?? 'null') as {
      workspaceId?: unknown;
      panelExpanded?: unknown;
      filtersBeforeReset?: unknown;
      canRedoReset?: unknown;
    } | null;
    if (stored?.workspaceId === workspaceId) {
      const criteria = readCriteria(stored);
      if (criteria) {
        const { panelExpanded } = stored;
        const filtersBeforeReset = readCriteria(stored.filtersBeforeReset);
        return {
          ...criteria,
          panelExpanded:
            typeof panelExpanded === 'boolean' ? panelExpanded : defaultFilters.panelExpanded,
          filtersBeforeReset,
          canRedoReset: !filtersBeforeReset && stored.canRedoReset === true ? true : undefined,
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
