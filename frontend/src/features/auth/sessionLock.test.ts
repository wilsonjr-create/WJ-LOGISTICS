import { describe, expect, it, vi } from 'vitest';
import {
  createBrowserSessionLock,
  createSessionLock,
  SESSION_LOCK_NAME,
  SessionCoordinationError,
} from './sessionLock';
import type { SessionLockProvider } from './sessionLock';

function createQueuedProvider(): SessionLockProvider {
  let tail: Promise<unknown> = Promise.resolve();

  return {
    request<T>(
      _name: string,
      _options: { mode: 'exclusive' },
      callback: () => Promise<T>,
    ): Promise<T> {
      const result = tail.then(callback);

      tail = result.catch(() => undefined);

      return result;
    },
  };
}

describe('secure session lock', () => {
  it('fails closed without a lock provider', async () => {
    const operation = vi.fn(async () => 'result');
    const lock = createSessionLock(undefined, true);

    await expect(lock(operation)).rejects.toBeInstanceOf(SessionCoordinationError);

    expect(operation).not.toHaveBeenCalled();
  });

  it('fails closed in an insecure context', async () => {
    const operation = vi.fn(async () => 'result');
    const lock = createSessionLock(createQueuedProvider(), false);

    await expect(lock(operation)).rejects.toBeInstanceOf(SessionCoordinationError);

    expect(operation).not.toHaveBeenCalled();
  });

  it('uses a stable exclusive authentication lock', async () => {
    const provider = createQueuedProvider();
    const request = vi.spyOn(provider, 'request');
    const lock = createSessionLock(provider, true);

    const operation = async () => 42;

    await expect(lock(operation)).resolves.toBe(42);

    expect(request).toHaveBeenCalledWith(SESSION_LOCK_NAME, { mode: 'exclusive' }, operation);
  });

  it('serializes operations sharing the lock provider', async () => {
    const provider = createQueuedProvider();
    const firstTab = createSessionLock(provider, true);
    const secondTab = createSessionLock(provider, true);
    const events: string[] = [];

    let release = () => {};

    const gate = new Promise<void>((resolve) => {
      release = resolve;
    });

    const first = firstTab(async () => {
      events.push('first-start');
      await gate;
      events.push('first-end');
    });

    const second = secondTab(async () => {
      events.push('second-start');
    });

    await Promise.resolve();

    expect(events).toEqual(['first-start']);

    release();

    await Promise.all([first, second]);

    expect(events).toEqual(['first-start', 'first-end', 'second-start']);
  });

  it('releases the queue when an operation fails', async () => {
    const provider = createQueuedProvider();
    const lock = createSessionLock(provider, true);

    await expect(
      lock(async () => {
        throw new Error('synthetic failure');
      }),
    ).rejects.toThrow('synthetic failure');

    await expect(lock(async () => 'next')).resolves.toBe('next');
  });

  it('uses the browser runtime capabilities', async () => {
    const lock = createBrowserSessionLock();

    expect(typeof lock).toBe('function');

    if (!globalThis.navigator?.locks || !globalThis.isSecureContext) {
      await expect(lock(async () => undefined)).rejects.toBeInstanceOf(SessionCoordinationError);
    }
  });
});
