import { render, screen, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { Panel } from './Panel';

describe('Panel', () => {
  it('provides an accessible named region', () => {
    render(
      <Panel labelledBy="fleet-heading">
        <h2 id="fleet-heading">Fleet overview</h2>
        <p>Fleet content</p>
      </Panel>,
    );

    const panel = screen.getByRole('region', { name: 'Fleet overview' });

    expect(within(panel).getByText('Fleet content')).toBeInTheDocument();
    expect(panel).toHaveClass('bg-wj-panel');
  });

  it('accepts contextual layout classes', () => {
    render(
      <Panel labelledBy="finance-heading" className="p-8">
        <h2 id="finance-heading">Finance</h2>
      </Panel>,
    );

    expect(screen.getByRole('region')).toHaveClass('p-8');
  });
});
