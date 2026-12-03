import { useSyncExternalStore } from 'react';
import type { ReactiveSession } from './reactiveSession';
import type { SessionSnapshot } from './sessionManager';

const serverSnapshot: SessionSnapshot = Object.freeze({
  status: 'anonymous',
});

export function useSession(store: ReactiveSession): SessionSnapshot {
  return useSyncExternalStore(store.subscribe, store.getSnapshot, () => serverSnapshot);
}
