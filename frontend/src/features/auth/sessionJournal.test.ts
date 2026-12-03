import { describe, expect, it, vi } from 'vitest';
import {
  createBrowserSessionJournal,
  createSessionJournal,
  SESSION_JOURNAL_KEY,
  SessionJournalError,
} from './sessionJournal';
import type { JournalRecord, JournalStorage, JournalStatus } from './sessionJournal';

function fixture(initial: string | null = null) {
  let value = initial;

  const storage: JournalStorage = {
    getItem: vi.fn(() => value),
    setItem: vi.fn((_key, next) => {
      value = next;
    }),
  };

  return {
    journal: createSessionJournal(storage),
    storage,
    raw: () => value,
  };
}

describe('session security journal', () => {
  it('starts with no coordination record', () => {
    const { journal, storage } = fixture();

    expect(journal.read()).toBeNull();
    expect(storage.getItem).toHaveBeenCalledWith(SESSION_JOURNAL_KEY);
  });

  it.each(['ready', 'pending', 'uncertain', 'signed-out'] as const)(
    'round-trips the %s state',
    (status) => {
      const { journal } = fixture();

      const record: JournalRecord = {
        generation: 'session-1',
        status,
      };

      journal.write(record);

      expect(journal.read()).toEqual(record);
    },
  );

  it('persists only non-secret coordination metadata', () => {
    const { journal, raw } = fixture();

    const record = {
      generation: 'session-1',
      status: 'ready' as const,
      accessToken: 'synthetic-secret',
      password: 'synthetic-password',
      refreshToken: 'synthetic-refresh',
    };

    journal.write(record);

    expect(JSON.parse(raw() ?? '')).toEqual({
      generation: 'session-1',
      status: 'ready',
    });
  });

  it('discards unexpected properties when reading', () => {
    const { journal } = fixture(
      JSON.stringify({
        generation: 'session-1',
        status: 'ready',
        unexpected: 'discard',
      }),
    );

    expect(journal.read()).toEqual({
      generation: 'session-1',
      status: 'ready',
    });
  });

  it.each([
    '{invalid',
    'null',
    '[]',
    '"text"',
    '{}',
    '{"generation":"","status":"ready"}',
    '{"generation":123,"status":"ready"}',
    '{"generation":"invalid generation","status":"ready"}',
    '{"generation":"session-1","status":"unknown"}',
  ])('rejects invalid stored state: %s', (raw) => {
    const { journal } = fixture(raw);

    expect(() => journal.read()).toThrow(SessionJournalError);
  });

  it('rejects invalid records before writing', () => {
    const { journal, storage } = fixture();

    expect(() =>
      journal.write({
        generation: 'session-1',
        status: 'invalid' as JournalStatus,
      }),
    ).toThrow(SessionJournalError);

    expect(storage.setItem).not.toHaveBeenCalled();
  });

  it('fails closed when storage cannot be read', () => {
    const journal = createSessionJournal({
      getItem: () => {
        throw new Error('storage unavailable');
      },
      setItem: vi.fn(),
    });

    expect(() => journal.read()).toThrow(SessionJournalError);
  });

  it('fails closed when storage cannot be written', () => {
    const journal = createSessionJournal({
      getItem: () => null,
      setItem: () => {
        throw new Error('storage unavailable');
      },
    });

    expect(() =>
      journal.write({
        generation: 'session-1',
        status: 'pending',
      }),
    ).toThrow(SessionJournalError);
  });

  it('uses the browser storage adapter without storing credentials', () => {
    const previous = localStorage.getItem(SESSION_JOURNAL_KEY);

    try {
      const journal = createBrowserSessionJournal();

      journal.write({
        generation: 'browser-test',
        status: 'signed-out',
      });

      expect(journal.read()).toEqual({
        generation: 'browser-test',
        status: 'signed-out',
      });
    } finally {
      if (previous === null) {
        localStorage.removeItem(SESSION_JOURNAL_KEY);
      } else {
        localStorage.setItem(SESSION_JOURNAL_KEY, previous);
      }
    }
  });
});
