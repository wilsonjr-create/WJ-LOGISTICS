import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { App } from './App';

describe('Application foundation', () => {
  it('renders the WJ Logistics application identity', () => {
    render(<App />);

    expect(
      screen.getByRole('heading', {
        level: 1,
        name: 'WJ Logistics',
      }),
    ).toBeInTheDocument();
  });

  it('provides a main application landmark', () => {
    render(<App />);

    expect(screen.getByRole('main')).toBeInTheDocument();
  });

  it('identifies the current engineering stage', () => {
    render(<App />);

    expect(screen.getByText('Frontend engineering foundation.')).toBeInTheDocument();
  });

  it('announces initialization through an accessible status', () => {
    render(<App />);

    expect(screen.getByRole('status')).toHaveTextContent('Application foundation initialized.');
  });

  it('does not expose placeholder operational controls', () => {
    render(<App />);

    expect(screen.queryByRole('button')).not.toBeInTheDocument();
    expect(screen.queryByRole('link')).not.toBeInTheDocument();
  });
});
