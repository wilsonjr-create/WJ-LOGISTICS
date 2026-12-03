import { describe, expect, it } from 'vitest';
import { ApiError, classifyStatus } from './ApiError';

describe('API errors', () => {
  it.each([
    [400, 'validation'],
    [422, 'validation'],
    [401, 'unauthorized'],
    [403, 'forbidden'],
    [429, 'rate-limited'],
    [500, 'unavailable'],
    [503, 'unavailable'],
    [599, 'unavailable'],
    [404, 'unexpected'],
    [600, 'unexpected'],
  ])('classifies HTTP status %s', (status, kind) => {
    expect(classifyStatus(status as number)).toBe(kind);
  });

  it('provides safe default error information', () => {
    const error = new ApiError('network');

    expect(error.name).toBe('ApiError');
    expect(error.status).toBeNull();
    expect(error.correlationId).toBeNull();
    expect(error.message).toBe('API request failed: network');
  });

  it('preserves safe HTTP diagnostics', () => {
    const error = new ApiError('forbidden', 403, 'correlation-1');

    expect(error.status).toBe(403);
    expect(error.correlationId).toBe('correlation-1');
  });
});
