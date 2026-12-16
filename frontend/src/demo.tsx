import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { DemoControlTower } from './features/demo/DemoControlTower';
import { InstitutionalSite } from './features/institutional/InstitutionalSite';
import './styles/index.css';

const root = document.getElementById('root');

if (root === null) {
  throw new Error('Application root is unavailable.');
}

const path = window.location.pathname.replace(/\/+$/, '') || '/';
const demoEnabled = window.location.protocol === 'https:';

createRoot(root).render(
  <StrictMode>
    {demoEnabled && path === '/demo' ? (
      <DemoControlTower />
    ) : (
      <InstitutionalSite path={path} demoEnabled={demoEnabled} />
    )}
  </StrictMode>,
);
