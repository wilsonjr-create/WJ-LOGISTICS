import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { DemoEntry } from './app/DemoEntry';
import './styles/index.css';

const root = document.getElementById('root');

if (root === null) {
  throw new Error('Application root is unavailable.');
}

const path = window.location.pathname.replace(/\/+$/, '') || '/';
const demoEnabled = window.location.protocol === 'https:';

createRoot(root).render(
  <StrictMode>
    <DemoEntry path={path} demoEnabled={demoEnabled} />
  </StrictMode>,
);
