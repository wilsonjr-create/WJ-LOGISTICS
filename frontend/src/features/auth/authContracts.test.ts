import { describe, expect, it } from 'vitest';
import { parseAuthenticationResponse, parseCsrfChallenge, userRoles } from './authContracts';

const valid = {
  accessToken: 'synthetic-access-token',
  tokenType: 'Bearer',
  expiresIn: 900,
  userId: '00000000-0000-4000-8000-000000000001',
  fullName: 'Test Operator',
  email: 'operator@example.test',
  role: userRoles[0],
};

describe('authentication response contracts', () => {
  it('parses a valid authentication response', () => {
    expect(parseAuthenticationResponse(valid)).toEqual(valid);
  });

  it.each(userRoles)('accepts the backend role %s', (role) => {
    expect(parseAuthenticationResponse({ ...valid, role }).role).toBe(role);
  });

  it('does not retain unexpected response properties', () => {
    const result = parseAuthenticationResponse({
      ...valid,
      unexpectedSecret: 'discard-this-value',
    });

    expect(result).not.toHaveProperty('unexpectedSecret');
  });

  it.each([null, undefined, [], 'invalid', 1])('rejects invalid response shape %s', (value) => {
    expect(() => parseAuthenticationResponse(value)).toThrow();
  });

  it.each([
    { accessToken: '' },
    { accessToken: null },
    { tokenType: 'Basic' },
    { expiresIn: '900' },
    { expiresIn: 0 },
    { expiresIn: -1 },
    { expiresIn: 1.5 },
    { expiresIn: Number.NaN },
    { userId: '' },
    { fullName: ' ' },
    { email: null },
    { role: 'UNKNOWN_ROLE' },
  ])('rejects invalid authentication fields', (override) => {
    expect(() => parseAuthenticationResponse({ ...valid, ...override })).toThrow();
  });
});

describe('CSRF response contracts', () => {
  it('parses the expected CSRF challenge', () => {
    expect(
      parseCsrfChallenge({
        headerName: 'X-XSRF-TOKEN',
        token: 'synthetic-csrf-token',
      }),
    ).toEqual({
      headerName: 'X-XSRF-TOKEN',
      token: 'synthetic-csrf-token',
    });
  });

  it.each([
    null,
    {},
    [],
    { headerName: 'Authorization', token: 'token' },
    { headerName: 'X-XSRF-TOKEN', token: '' },
    { headerName: 'X-XSRF-TOKEN', token: 123 },
  ])('rejects invalid CSRF challenges', (value) => {
    expect(() => parseCsrfChallenge(value)).toThrow();
  });
});
