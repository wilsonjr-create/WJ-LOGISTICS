import { createHttpClient } from '../../shared/api/httpClient';
import { LoginPage } from './LoginPage';
import { createBrowserSession } from './browserSession';
import './login.css';

const artwork = '/brand/wj-hero.webp';

const baseUrl = import.meta.env.VITE_API_BASE_URL || 'https://localhost:8080';
const session = createBrowserSession(baseUrl);
const client = createHttpClient({ baseUrl });

export function LoginEntry() {
  return <LoginPage store={session} artwork={artwork} client={client} />;
}
