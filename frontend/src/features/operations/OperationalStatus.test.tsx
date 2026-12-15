import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { OperationalStatus } from './OperationalStatus';

describe('operational status presentation', () => {
  it.each([
    ['AVAILABLE', 'text-wj-success'],
    ['ACTIVE', 'text-wj-success'],
    ['READY', 'text-wj-success'],
    ['COMPLETED', 'text-wj-success'],
    ['DELIVERED', 'text-wj-success'],
    ['PLANNED', 'text-wj-warning'],
    ['PENDING', 'text-wj-warning'],
    ['IN_MAINTENANCE', 'text-wj-warning'],
    ['IN_TRANSIT', 'text-wj-info'],
    ['OUT_OF_SERVICE', 'text-wj-critical'],
    ['EXPIRED', 'text-wj-critical'],
    ['INACTIVE', 'text-wj-muted'],
    ['UNAVAILABLE', 'text-wj-muted'],
    ['CANCELLED', 'text-wj-muted'],
    ['UNKNOWN', 'text-wj-muted'],
  ])('renders %s with a visible label and semantic tone', (status, tone) => {
    render(<OperationalStatus status={status}>Operational state</OperationalStatus>);

    expect(screen.getByText('Operational state')).toHaveClass(tone);
  });
});
