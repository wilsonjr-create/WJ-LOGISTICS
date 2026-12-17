import { useState } from 'react';
import { fireEvent, render, screen, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { EnterpriseWorkspace } from './EnterpriseWorkspace';
import { EnterpriseNavigationContext } from './enterpriseNavigation';
import type { EnterprisePage } from './enterpriseNavigation';
import { FleetSimulationContext } from './fleetSimulationContext';
import type { FleetVehicle } from './fleetSimulationContext';

vi.mock('./SpainWeatherTile', () => ({ SpainWeatherTile: () => <div>Weather provider</div> }));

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
          workspaceId="design-lab-test"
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

describe('approved design lab overview', () => {
  beforeEach(() => sessionStorage.clear());

  it('keeps the selected shipment, assigned driver and vehicle in the same overview', () => {
    render(<Harness />);
    const list = screen.getByRole('region', { name: 'Deliveries in operation' });
    fireEvent.click(within(list).getByRole('button', { name: /WJ-c/ }));
    expect(within(list).getByRole('button', { name: /WJ-c/ })).toHaveAttribute(
      'aria-pressed',
      'true',
    );
    expect(
      within(screen.getByRole('region', { name: 'Delivery journey' })).getByText(/Madrid → Burgos/),
    ).toBeInTheDocument();
    expect(
      within(screen.getByRole('region', { name: 'Assigned driver' })).getByText('Laura Martín'),
    ).toBeInTheDocument();
    expect(
      within(screen.getByRole('region', { name: 'Vehicle and cargo' })).getByText('MAN TGX'),
    ).toBeInTheDocument();
    fireEvent.click(
      within(screen.getByRole('region', { name: 'Assigned driver' })).getByRole('button', {
        name: 'Dispatch',
      }),
    );
    expect(within(list).getByRole('button', { name: /WJ-c.*In transit/ })).toBeInTheDocument();
  });

  it('uses a shared driver search for the card list and delivery table and disables empty export', () => {
    render(<Harness />);
    const list = screen.getByRole('region', { name: 'Deliveries in operation' });
    fireEvent.change(screen.getByRole('searchbox'), { target: { value: 'Carlos' } });
    expect(within(list).getAllByRole('button')).toHaveLength(1);
    expect(within(list).getByRole('button', { name: /WJ-b/ })).toHaveAttribute(
      'aria-pressed',
      'true',
    );
    expect(within(screen.getByRole('table')).getAllByRole('row')).toHaveLength(2);
    fireEvent.change(screen.getByRole('searchbox'), { target: { value: 'unmatched' } });
    expect(within(list).queryByRole('button')).toBeNull();
    expect(screen.getByRole('button', { name: 'Export CSV' })).toBeDisabled();
  });

  it('records the existing driver notice from the selected overview card', () => {
    render(<Harness />);
    const driver = screen.getByRole('region', { name: 'Assigned driver' });
    fireEvent.click(within(driver).getByRole('button', { name: 'Send notice' }));
    const profile = within(driver).getByRole('region', { name: 'Driver profile' });
    fireEvent.click(within(profile).getByRole('button', { name: 'Mandatory stop' }));
    expect(within(profile).getByText('Notice recorded in simulation')).toBeInTheDocument();
  });
});
