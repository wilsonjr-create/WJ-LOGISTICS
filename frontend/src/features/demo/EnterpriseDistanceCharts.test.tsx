import { act, render, screen, within } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { EnterpriseDistanceCharts } from './EnterpriseDistanceCharts';
import type { FleetVehicle } from './fleetSimulationContext';

const vehicle: FleetVehicle = {
  id: 'b',
  origin: 'Madrid',
  destination: 'Valencia',
  reference: 'WJ-b',
  status: 'IN_TRANSIT',
  progress: 0.4,
  road: {
    destination: 'Valencia',
    stops: ['Madrid', 'Valencia'],
    positions: [],
    cumulative: [],
    distanceKm: 400,
  },
};

describe('live operational charts', () => {
  it('samples actual distance changes and resets the chart after a restart', () => {
    vi.useFakeTimers();
    try {
      const select = vi.fn();
      const { rerender, unmount } = render(
        <EnterpriseDistanceCharts vehicles={[vehicle]} language="en" select={select} />,
      );
      const movement = screen.getByRole('region', { name: 'Network movement' });
      expect(within(movement).getByText('Collecting simulation measurements…')).toBeInTheDocument();
      rerender(
        <EnterpriseDistanceCharts
          vehicles={[{ ...vehicle, progress: 0.5 }]}
          language="en"
          select={select}
        />,
      );
      act(() => {
        vi.advanceTimersByTime(2000);
      });
      expect(within(movement).getByRole('img')).toHaveAccessibleName(/40 km.*2 s/);
      rerender(
        <EnterpriseDistanceCharts
          vehicles={[{ ...vehicle, progress: 0.1 }]}
          language="en"
          select={select}
        />,
      );
      act(() => {
        vi.advanceTimersByTime(2000);
      });
      expect(within(movement).getByRole('img')).toHaveAccessibleName(/0 km.*0 s/);
      unmount();
      expect(vi.getTimerCount()).toBe(0);
    } finally {
      vi.useRealTimers();
    }
  });
});
