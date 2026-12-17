import { useState } from 'react';
import { fireEvent, render, screen, within } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { EnterpriseWorkspace } from './EnterpriseWorkspace';
import { EnterpriseNavigationContext } from './enterpriseNavigation';
import type { EnterprisePage } from './enterpriseNavigation';
import { FleetSimulationContext } from './fleetSimulationContext';
import type { FleetVehicle } from './fleetSimulationContext';

vi.mock('./DemoFleetMap', () => ({
  DemoFleetMap: ({
    selectedId,
    onSelect,
  }: {
    selectedId?: string;
    onSelect?: (id: string) => void;
  }) => (
    <button type="button" onClick={() => onSelect?.('b')}>
      {selectedId ?? 'Map'}
    </button>
  ),
}));

const createVehicle = (
  id: string,
  destination: string,
  status: FleetVehicle['status'],
  progress: number,
): FleetVehicle => ({
  id,
  destination,
  origin: 'Madrid',
  reference: 'WJ-' + id,
  status,
  progress,
  road: {
    destination,
    stops: ['Madrid', destination],
    positions: [],
    cumulative: [],
    distanceKm: 400,
  },
});
const initial = [
  createVehicle('a', 'Córdoba', 'DELIVERED', 1),
  createVehicle('b', 'Valencia', 'IN_TRANSIT', 0.4),
  createVehicle('c', 'Burgos', 'PLANNED', 0),
];

function Harness() {
  const [page, navigate] = useState<EnterprisePage>('overview');
  const [vehicles, setVehicles] = useState(initial);
  return (
    <EnterpriseNavigationContext.Provider value={{ page, navigate }}>
      <FleetSimulationContext.Provider
        value={{
          vehicles,
          ready: true,
          error: false,
          paused: false,
          speed: 1,
          setPaused: vi.fn(),
          setSpeed: vi.fn(),
          retry: vi.fn(),
          restart: vi.fn(),
          select: vi.fn(),
          overview: vi.fn(),
          dispatch: (id) =>
            setVehicles((previous) =>
              previous.map((vehicle) =>
                vehicle.id === id ? { ...vehicle, status: 'IN_TRANSIT' } : vehicle,
              ),
            ),
        }}
      >
        <nav>
          {(['overview', 'tracking', 'deliveries', 'fleet', 'history', 'analytics'] as const).map(
            (p) => (
              <button key={p} onClick={() => navigate(p)}>
                {p}
              </button>
            ),
          )}
        </nav>
        <EnterpriseWorkspace
          language="en"
          completed={new Map()}
          failed={false}
          onRetry={vi.fn()}
          historyContent={<p>Original history</p>}
        >
          <p>Legacy workspace</p>
        </EnterpriseWorkspace>
      </FleetSimulationContext.Provider>
    </EnterpriseNavigationContext.Provider>
  );
}

describe('enterprise route monitor', () => {
  it('shows distance-weighted progress and opens the selected route', () => {
    render(<Harness />);
    const monitor = screen.getByRole('region', { name: 'Route monitor' });
    expect(monitor.querySelector('.wj-e-monitor-total')).toHaveTextContent('560 / 1,200 km');
    expect(within(monitor).getByText('47%', { exact: true })).toBeInTheDocument();
    const routes = within(monitor)
      .getAllByRole('button')
      .filter((button) => button.classList.contains('wj-e-monitor-route'));
    expect(routes).toHaveLength(3);
    expect(routes[0]).toHaveAccessibleName(/Valencia/);
    fireEvent.click(within(monitor).getByRole('button', { name: /Valencia/ }));
    expect(screen.getByText('TR-WJ-b')).toBeInTheDocument();
  });
  it('opens the tracking page with all routes', () => {
    render(<Harness />);
    fireEvent.click(
      within(screen.getByRole('region', { name: 'Route monitor' })).getByRole('button', {
        name: 'Track all routes',
      }),
    );
    expect(screen.getByRole('button', { name: 'All routes' })).toHaveAttribute(
      'aria-pressed',
      'true',
    );
  });
});
