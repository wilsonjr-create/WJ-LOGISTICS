import { fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it } from 'vitest';
import { InstitutionalSite } from './InstitutionalSite';
import { content, navigationPaths } from './content';
import { LANGUAGE_KEY } from './language';

afterEach(() => {
  localStorage.clear();
  document.documentElement.lang = 'en';
});

describe('institutional website', () => {
  it('renders the approved hero asset and real access links', () => {
    const { container } = render(<InstitutionalSite path="/" />);

    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent(content.en.headline);

    expect(container.querySelector('.wj-hero-image')).toHaveAttribute('src', '/brand/wj-hero.webp');

    for (const link of screen.getAllByRole('link', { name: content.en.secure })) {
      expect(link).toHaveAttribute('href', '/login');
    }

    expect(screen.getAllByRole('link', { name: content.en.demo })[0]).toHaveAttribute(
      'href',
      '/demo',
    );
  });

  it.each(navigationPaths)('renders the correct active navigation for %s', (path) => {
    render(<InstitutionalSite path={path} />);

    const current = screen.getByRole('link', { current: 'page' });
    expect(current).toHaveAttribute('href', path);
    expect(screen.getAllByRole('heading', { level: 1 })).toHaveLength(1);
  });

  it.each(['platform', 'solutions', 'technology', 'about', 'demo'] as const)(
    'renders independent content for %s',
    (page) => {
      render(<InstitutionalSite path={`/${page}`} />);

      expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent(
        content.en.pages[page].title,
      );

      expect(screen.getAllByRole('article')).toHaveLength(content.en.pages[page].topics.length);
    },
  );

  it('translates the page and persists the selected language', () => {
    render(<InstitutionalSite path="/" />);

    fireEvent.change(screen.getByRole('combobox', { name: 'Language' }), {
      target: { value: 'pt' },
    });

    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent(content.pt.headline);
    expect(document.documentElement.lang).toBe('pt');
    expect(localStorage.getItem(LANGUAGE_KEY)).toBe('pt');

    fireEvent.change(screen.getByRole('combobox', { name: 'Idioma' }), {
      target: { value: 'es' },
    });

    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent(content.es.headline);
    expect(document.documentElement.lang).toBe('es');
    expect(localStorage.getItem(LANGUAGE_KEY)).toBe('es');
  });

  it('restores the saved preference on a separate page', () => {
    localStorage.setItem(LANGUAGE_KEY, 'pt');
    render(<InstitutionalSite path="/technology" />);

    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent(
      content.pt.pages.technology.title,
    );
  });

  it('toggles accessible mobile navigation', () => {
    render(<InstitutionalSite path="/" />);

    const menu = screen.getByRole('button', { name: 'Menu' });

    expect(menu).toHaveAttribute('aria-expanded', 'false');
    fireEvent.click(menu);
    expect(menu).toHaveAttribute('aria-expanded', 'true');
    fireEvent.click(menu);
    expect(menu).toHaveAttribute('aria-expanded', 'false');
  });

  it('does not claim that demo provisioning is implemented', () => {
    render(<InstitutionalSite path="/demo" />);

    expect(screen.getByText(content.en.pages.demo.description)).toBeInTheDocument();

    expect(screen.queryByRole('button', { name: /start demo/i })).not.toBeInTheDocument();
  });

  it('provides a safe return path for unknown routes', () => {
    render(<InstitutionalSite path="/unknown" />);

    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('404');
    expect(screen.getAllByRole('link', { name: 'Home' })).toHaveLength(2);
  });
});
