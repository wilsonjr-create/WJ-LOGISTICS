import { LoginPage } from './LoginPage';
import { createBrowserSession } from './browserSession';
import './login.css';

const artwork = '/brand/wj-institutional.png';

const session = createBrowserSession(import.meta.env.VITE_API_BASE_URL || 'https://localhost:8080');

export function LoginEntry() {
  return <LoginPage store={session} artwork={artwork} />;
}
