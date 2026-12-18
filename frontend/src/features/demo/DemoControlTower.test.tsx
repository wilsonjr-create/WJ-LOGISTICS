import { fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { DemoControlTower } from './DemoControlTower';
import { readEnterpriseTheme, saveEnterpriseTheme } from './enterpriseTheme';
import { saveLanguage } from '../institutional/language';

vi.mock('./DemoSessionPanel', () => ({
  DemoSessionPanel: ({ autoStart }: { autoStart?: boolean }) => (
    <div data-enterprise-workspace>{autoStart ? 'Direct demo workspace' : 'Manual demo entry'}</div>
  ),
}));

beforeEach(() => {
  localStorage.clear();
  window.history.replaceState(null, '', '/');
  saveLanguage('en');
});
afterEach(() => localStorage.clear());

describe('enterprise appearance', () => {
  it('renders a single accessible theme toggle and persists the selection', () => {
    const { container, unmount } = render(<DemoControlTower />);
    expect(container.querySelector('.wj-enterprise')).toHaveAttribute('data-theme', 'light');
    fireEvent.click(screen.getByRole('button', { name: 'Switch to dark theme' }));
    expect(container.querySelector('.wj-enterprise')).toHaveAttribute('data-theme', 'dark');
    expect(readEnterpriseTheme()).toBe('dark');
    unmount();
    const next = render(<DemoControlTower />);
    expect(next.container.querySelector('.wj-enterprise')).toHaveAttribute('data-theme', 'dark');
    fireEvent.click(screen.getByRole('button', { name: 'Switch to light theme' }));
    expect(next.container.querySelector('.wj-enterprise')).toHaveAttribute('data-theme', 'light');
    expect(readEnterpriseTheme()).toBe('light');
  });
  it('localizes the appearance button without changing the saved choice', () => {
    saveLanguage('pt');
    saveEnterpriseTheme('dark');
    const { container } = render(<DemoControlTower />);
    expect(screen.getByRole('button', { name: 'Ativar tema claro' })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Idioma: Português' }));
    fireEvent.click(screen.getByRole('button', { name: 'ES Español' }));
    expect(screen.getByRole('button', { name: 'Activar tema claro' })).toBeInTheDocument();
    expect(container.querySelector('.wj-enterprise')).toHaveAttribute('data-theme', 'dark');
  });
  it('falls back to light if browser storage is unavailable', () => {
    const read = vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('blocked');
    });
    const write = vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('blocked');
    });
    try {
      expect(readEnterpriseTheme()).toBe('light');
      expect(() => saveEnterpriseTheme('dark')).not.toThrow();
    } finally {
      read.mockRestore();
      write.mockRestore();
    }
  });
});

describe('enterprise navigation', () => {
  it('opens the direct-entry workspace instead of a second welcome screen', () => {
    render(<DemoControlTower />);
    expect(screen.getByText('Direct demo workspace')).toBeVisible();
    expect(screen.queryByText('Manual demo entry')).not.toBeInTheDocument();
    expect(screen.queryByText('Explore the WJ Logistics control tower.')).not.toBeInTheDocument();
  });

  it('groups the ten destinations and supports manual collapse and expansion', () => {
    const { container } = render(<DemoControlTower />);
    const nav = screen.getByRole('navigation', { name: 'Operations navigation' });
    expect(nav.querySelectorAll('button')).toHaveLength(10);
    expect(screen.getByRole('heading', { name: 'Operations' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Reports' })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Collapse navigation' }));
    expect(container.querySelector('.wj-enterprise')).toHaveAttribute('data-nav', 'compact');
    expect(screen.getByRole('button', { name: 'Expand navigation' })).toHaveAttribute(
      'aria-expanded',
      'false',
    );
    fireEvent.click(screen.getByRole('button', { name: 'Expand navigation' }));
    expect(container.querySelector('.wj-enterprise')).toHaveAttribute('data-nav', 'full');
  });
});
