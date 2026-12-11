import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { InstitutionalSite } from './features/institutional/InstitutionalSite';
import './styles/index.css';

const root = document.getElementById('root');

if (root === null) {
  throw new Error('Application root is unavailable.');
}

createRoot(root).render(
  <StrictMode>
    <InstitutionalSite
      path={window.location.pathname.replace(/\/+$/, '') || '/'}
      demoEnabled={window.location.protocol === 'https:'}
    />
  </StrictMode>,
);
