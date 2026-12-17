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

describe('enterprise operations overview', () => {
  it('keeps the map, delivery table and route comparison in one independent column', () => {
    render(<Harness />);
    const main = document.querySelector('.wj-e-overview-main');
    const rail = document.querySelector('.wj-e-overview-grid > aside');
    expect(main).toContainElement(screen.getByRole('button', { name: 'Map' }));
    expect(main).toContainElement(screen.getByRole('table'));
    expect(main).toContainElement(
      screen.getByRole('region', { name: 'Route distance comparison' }),
    );
    expect(rail).toContainElement(screen.getByRole('heading', { name: 'Operations activity' }));
  });
  it('compares covered and remaining distance and opens the selected route', () => {
    render(<Harness />);
    const chart = screen.getByRole('region', { name: 'Route distance comparison' });
    expect(
      within(chart).getByRole('button', { name: /Valencia.*Covered: 160 km.*Remaining: 240 km/ }),
    ).toBeInTheDocument();
    fireEvent.click(within(chart).getByRole('button', { name: /Valencia/ }));
    expect(screen.getByText('TR-WJ-b')).toBeInTheDocument();
  });
  it('disables export when the current filters match no deliveries', () => {
    render(<Harness />);
    const button = screen.getByRole('button', { name: 'Export CSV' });
    expect(button).toBeEnabled();
    fireEvent.change(screen.getByRole('searchbox'), { target: { value: 'no matching delivery' } });
    expect(button).toBeDisabled();
  });
});
