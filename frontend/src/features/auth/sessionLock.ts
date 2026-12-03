export type SessionLock = <T>(operation: () => Promise<T>) => Promise<T>;

export interface SessionLockProvider {
  request<T>(name: string, options: { mode: 'exclusive' }, callback: () => Promise<T>): Promise<T>;
}

export class SessionCoordinationError extends Error {
  constructor() {
    super('Secure session coordination is unavailable.');
    this.name = 'SessionCoordinationError';
  }
}

export const SESSION_LOCK_NAME = 'wj-logistics-auth-session-v1';

export function createSessionLock(
  provider: SessionLockProvider | undefined,
  secureContext: boolean,
): SessionLock {
  return async <T>(operation: () => Promise<T>): Promise<T> => {
    if (!secureContext || !provider) {
      throw new SessionCoordinationError();
    }

    return provider.request(SESSION_LOCK_NAME, { mode: 'exclusive' }, operation);
  };
}

export function createBrowserSessionLock(): SessionLock {
  return createSessionLock(globalThis.navigator?.locks, globalThis.isSecureContext === true);
}
