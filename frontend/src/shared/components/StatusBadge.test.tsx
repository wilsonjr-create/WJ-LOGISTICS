import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { StatusBadge } from './StatusBadge';

describe('StatusBadge', () => {
  it('renders a neutral status by default', () => {
    render(<StatusBadge>Unavailable</StatusBadge>);

    expect(screen.getByText('Unavailable')).toHaveClass('text-wj-muted');
  });

  it.each([
    ['neutral', 'Pending', 'text-wj-muted'],
    ['success', 'Completed', 'text-wj-success'],
    ['warning', 'Delayed', 'text-wj-warning'],
    ['critical', 'Critical', 'text-wj-critical'],
    ['info', 'In transit', 'text-wj-info'],
  ] as const)('represents %s with visible text and semantic styling', (tone, text, color) => {
    render(<StatusBadge tone={tone}>{text}</StatusBadge>);

    expect(screen.getByText(text)).toBeVisible();
    expect(screen.getByText(text)).toHaveClass(color);
  });
});
