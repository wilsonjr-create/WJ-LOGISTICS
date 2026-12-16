import { useState } from 'react';
import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import type { Language } from '../institutional/content';
import { EnterpriseLanguageSelector } from './EnterpriseLanguageSelector';
import { enterpriseLocale, madridTimeZone } from './enterpriseLocale';

function Harness() {
  const [language, setLanguage] = useState<Language>('en');
  return <EnterpriseLanguageSelector language={language} label="Language" onChange={setLanguage} />;
}

describe('enterprise language selection', () => {
  it('selects the native language label and closes the menu', () => {
    render(<Harness />);
    fireEvent.click(screen.getByRole('button', { name: 'Language: English' }));
    const option = screen.getByRole('button', { name: 'PT Português' });
    fireEvent.click(option);
    expect(screen.getByRole('button', { name: 'Language: Português' })).toHaveAttribute(
      'aria-expanded',
      'false',
    );
    fireEvent.click(screen.getByRole('button', { name: 'Language: Português' }));
    expect(screen.getByRole('button', { name: 'PT Português' })).toHaveAttribute(
      'aria-pressed',
      'true',
    );
  });

  it('closes on Escape and returns focus to its trigger', () => {
    render(<Harness />);
    const trigger = screen.getByRole('button', { name: 'Language: English' });
    fireEvent.click(trigger);
    fireEvent.keyDown(screen.getByRole('button', { name: 'ES Español' }), { key: 'Escape' });
    expect(trigger).toHaveAttribute('aria-expanded', 'false');
    expect(trigger).toHaveFocus();
  });

  it('uses regional locale codes and a consistent Madrid clock', () => {
    expect(['en', 'pt', 'es'].map((code) => enterpriseLocale(code as Language))).toEqual([
      'en-GB',
      'pt-BR',
      'es-ES',
    ]);
    const date = new Date('2026-12-16T21:00:00Z');
    expect(
      new Intl.DateTimeFormat('es-ES', {
        timeZone: madridTimeZone,
        hour: '2-digit',
        minute: '2-digit',
        hour12: false,
      }).format(date),
    ).toBe('22:00');
  });
});
