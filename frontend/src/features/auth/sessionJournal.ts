export const SESSION_JOURNAL_KEY = 'wj-logistics-session-journal-v1';

export type JournalStatus = 'ready' | 'pending' | 'uncertain' | 'signed-out';

export interface JournalRecord {
  readonly generation: string;
  readonly status: JournalStatus;
}

export interface JournalStorage {
  getItem(key: string): string | null;
  setItem(key: string, value: string): void;
}

export class SessionJournalError extends Error {
  constructor() {
    super('Session coordination state is unavailable or invalid.');
    this.name = 'SessionJournalError';
  }
}

function isJournalStatus(value: unknown): value is JournalStatus {
  return (
    value === 'ready' || value === 'pending' || value === 'uncertain' || value === 'signed-out'
  );
}

function isGeneration(value: unknown): value is string {
  return typeof value === 'string' && /^[a-zA-Z0-9_-]{1,128}$/.test(value);
}

function parseRecord(value: unknown): JournalRecord {
  if (typeof value !== 'object' || value === null || Array.isArray(value)) {
    throw new SessionJournalError();
  }

  const record = value as Record<string, unknown>;

  if (!isGeneration(record.generation) || !isJournalStatus(record.status)) {
    throw new SessionJournalError();
  }

  return Object.freeze({
    generation: record.generation,
    status: record.status,
  });
}

export function createSessionJournal(storage: JournalStorage) {
  function read(): JournalRecord | null {
    try {
      const raw = storage.getItem(SESSION_JOURNAL_KEY);

      if (raw === null) {
        return null;
      }

      return parseRecord(JSON.parse(raw) as unknown);
    } catch {
      throw new SessionJournalError();
    }
  }

  function write(record: JournalRecord): void {
    try {
      const validated = parseRecord(record);

      storage.setItem(SESSION_JOURNAL_KEY, JSON.stringify(validated));
    } catch {
      throw new SessionJournalError();
    }
  }

  return { read, write };
}

export function createBrowserSessionJournal() {
  return createSessionJournal({
    getItem: (key) => globalThis.localStorage.getItem(key),
    setItem: (key, value) => {
      globalThis.localStorage.setItem(key, value);
    },
  });
}

export type SessionJournal = ReturnType<typeof createSessionJournal>;
