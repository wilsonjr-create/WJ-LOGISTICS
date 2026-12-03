export type ApiErrorKind =
  | 'validation'
  | 'unauthorized'
  | 'forbidden'
  | 'rate-limited'
  | 'unavailable'
  | 'network'
  | 'timeout'
  | 'protocol'
  | 'unexpected';

export class ApiError extends Error {
  constructor(
    public readonly kind: ApiErrorKind,
    public readonly status: number | null = null,
    public readonly correlationId: string | null = null,
  ) {
    super(`API request failed: ${kind}`);
    this.name = 'ApiError';
  }
}

export function classifyStatus(status: number): ApiErrorKind {
  if (status === 400 || status === 422) {
    return 'validation';
  }

  if (status === 401) {
    return 'unauthorized';
  }

  if (status === 403) {
    return 'forbidden';
  }

  if (status === 429) {
    return 'rate-limited';
  }

  if (status >= 500 && status <= 599) {
    return 'unavailable';
  }

  return 'unexpected';
}
