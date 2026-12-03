import { createHttpClient } from '../../shared/api/httpClient';
import { createAuthApi } from './authApi';
import { createCoordinatedSession } from './coordinatedSession';
import { createBrowserSessionSignals, createReactiveSession } from './reactiveSession';
import { createBrowserSessionJournal } from './sessionJournal';
import { createBrowserSessionLock } from './sessionLock';

export function createBrowserSession(baseUrl: string) {
  const client = createHttpClient({ baseUrl });

  const session = createCoordinatedSession({
    api: createAuthApi(client),
    lock: createBrowserSessionLock(),
    journal: createBrowserSessionJournal(),
  });

  return createReactiveSession({
    session,
    signals: createBrowserSessionSignals(),
  });
}
