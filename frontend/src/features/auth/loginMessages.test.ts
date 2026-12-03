import { describe, expect, it } from 'vitest';
import { ApiError } from '../../shared/api/ApiError';
import { loginMessage } from './loginMessages';

describe('safe login messages', () => {
  it.each([
    ['unauthorized', 'Invalid email or password.'],
    ['validation', 'Please check your email and password.'],
    ['forbidden', 'Security verification failed. Please sign in again.'],
    ['rate-limited', 'Too many requests. Please try again later.'],
    ['network', 'The authentication service could not be reached. Please try again manually.'],
    ['timeout', 'The authentication service could not be reached. Please try again manually.'],
    ['unavailable', 'The authentication service could not be reached. Please try again manually.'],
    ['protocol', 'Authentication could not be completed securely.'],
    ['unexpected', 'Authentication could not be completed securely.'],
  ] as const)('maps %s to a safe message', (kind, expected) => {
    expect(loginMessage(new ApiError(kind))).toBe(expected);
  });

  it('never exposes arbitrary error details', () => {
    expect(loginMessage(new Error('private-server-detail'))).not.toContain('private-server-detail');
  });
});
