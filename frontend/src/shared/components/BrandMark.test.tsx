import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { BrandMark } from './BrandMark';

describe('BrandMark', () => {
  it('provides an accessible brand identity', () => {
    render(<BrandMark />);

    const mark = screen.getByRole('img', { name: 'WJ Logistics' });

    expect(mark).toHaveAttribute('src', '/brand/wj-mark.svg');
    expect(mark).toHaveAttribute('width', '390');
    expect(mark).toHaveAttribute('height', '235');
  });

  it('supports contextual layout classes', () => {
    render(<BrandMark className="mb-8" />);

    expect(screen.getByRole('img')).toHaveClass('mb-8');
  });

  it('renders the institutional vector lockup', () => {
    render(<BrandMark variant="lockup" />);

    const mark = screen.getByRole('img', { name: 'WJ Logistics' });

    expect(mark).toHaveAttribute('src', '/brand/wj-lockup.svg');
    expect(mark).toHaveAttribute('width', '640');
    expect(mark).toHaveAttribute('height', '220');
  });

  it('renders the compact brand for restricted spaces', () => {
    render(<BrandMark variant="compact" />);

    const mark = screen.getByRole('img', { name: 'WJ Logistics' });

    expect(mark).toHaveAttribute('src', '/favicon.svg');
    expect(mark).toHaveAttribute('width', '64');
    expect(mark).toHaveAttribute('height', '64');
  });

  it('prevents dragging the brand image', () => {
    render(<BrandMark />);

    expect(screen.getByRole('img')).toHaveAttribute('draggable', 'false');
  });
});
