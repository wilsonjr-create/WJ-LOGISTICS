import { ApiError } from '../../shared/api/ApiError';

export function loginMessage(error: unknown): string {
  if (!(error instanceof ApiError)) {
    return 'Secure authentication is unavailable. Please try again manually.';
  }

  switch (error.kind) {
    case 'unauthorized':
      return 'Invalid email or password.';
    case 'validation':
      return 'Please check your email and password.';
    case 'forbidden':
      return 'Security verification failed. Please sign in again.';
    case 'rate-limited':
      return 'Too many requests. Please try again later.';
    case 'network':
    case 'timeout':
    case 'unavailable':
      return 'The authentication service could not be reached. Please try again manually.';
    default:
      return 'Authentication could not be completed securely.';
  }
}
