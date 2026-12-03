import { LoginEntry } from './features/auth/LoginEntry';
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { App } from './app/App';
import './styles/index.css';

const root = document.getElementById('root');

if (root === null) {
  throw new Error('Application root is unavailable.');
}

createRoot(root).render(
  <StrictMode>{window.location.pathname === '/login' ? <LoginEntry /> : <App />}</StrictMode>,
);
