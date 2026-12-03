import { ApiError } from '../../shared/api/ApiError';

export const userRoles = ['ADMIN', 'MANAGER', 'DISPATCHER', 'DRIVER', 'VIEWER'] as const;

export type UserRole = (typeof userRoles)[number];

export interface LoginCredentials {
  email: string;
  password: string;
}

export interface CsrfChallenge {
  headerName: 'X-XSRF-TOKEN';
  token: string;
}

export interface AuthenticationResponse {
  accessToken: string;
  tokenType: 'Bearer';
  expiresIn: number;
  userId: string;
  fullName: string;
  email: string;
  role: UserRole;
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function isNonEmptyString(value: unknown): value is string {
  return typeof value === 'string' && value.trim().length > 0;
}

function isUserRole(value: unknown): value is UserRole {
  return userRoles.some((role) => role === value);
}

export function parseCsrfChallenge(value: unknown): CsrfChallenge {
  if (!isRecord(value) || value.headerName !== 'X-XSRF-TOKEN' || !isNonEmptyString(value.token)) {
    throw new ApiError('protocol');
  }

  return {
    headerName: value.headerName,
    token: value.token,
  };
}

export function parseAuthenticationResponse(value: unknown): AuthenticationResponse {
  if (
    !isRecord(value) ||
    !isNonEmptyString(value.accessToken) ||
    value.tokenType !== 'Bearer' ||
    typeof value.expiresIn !== 'number' ||
    !Number.isSafeInteger(value.expiresIn) ||
    value.expiresIn <= 0 ||
    !isNonEmptyString(value.userId) ||
    !isNonEmptyString(value.fullName) ||
    !isNonEmptyString(value.email) ||
    !isUserRole(value.role)
  ) {
    throw new ApiError('protocol');
  }

  return {
    accessToken: value.accessToken,
    tokenType: value.tokenType,
    expiresIn: value.expiresIn,
    userId: value.userId,
    fullName: value.fullName,
    email: value.email,
    role: value.role,
  };
}
