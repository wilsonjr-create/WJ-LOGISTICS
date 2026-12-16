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

describe('enterprise workspace', () => {
  it('keeps dispatch, filters, navigation and fleet synchronized', () => {
    render(<Harness />);
    const table = screen.getByRole('table');
    expect(within(table).getAllByRole('row')).toHaveLength(4);
    fireEvent.change(screen.getByRole('searchbox'), { target: { value: 'cordoba' } });
    expect(within(table).getAllByRole('row')).toHaveLength(2);
    fireEvent.change(screen.getByRole('searchbox'), { target: { value: '' } });
    fireEvent.click(within(table).getByRole('button', { name: 'Dispatch' }));
    expect(within(table).queryByRole('button', { name: 'Dispatch' })).toBeNull();
    fireEvent.click(screen.getByRole('button', { name: 'fleet' }));
    expect(screen.getByText('TR-WJ-c')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'analytics' }));
    expect(screen.getByText('Completion rate')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'history' }));
    expect(screen.getByText('Original history')).toBeInTheDocument();
  });

  it('dispatches from the overview queue and updates the operational status', () => {
    render(<Harness />);
    const queue = screen.getByRole('heading', { name: /Dispatch queue/ }).parentElement!;
    fireEvent.click(within(queue).getByRole('button', { name: 'Dispatch' }));
    expect(within(queue).getByText('No deliveries awaiting dispatch.')).toBeInTheDocument();
    expect(
      within(screen.getByRole('table')).queryByRole('button', { name: 'Dispatch' }),
    ).toBeNull();
  });

  it('selects a truck from the overview and opens tracking', () => {
    render(<Harness />);
    fireEvent.click(screen.getByRole('button', { name: 'Map' }));
    expect(screen.getByRole('button', { name: 'b' })).toBeInTheDocument();
    expect(screen.getByText('TR-WJ-b')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'All routes' }));
    expect(screen.getByRole('button', { name: 'Map' })).toBeInTheDocument();
  });

  it('preserves the legacy workspace outside the enterprise demo', () => {
    render(
      <EnterpriseWorkspace
        language="en"
        completed={new Map()}
        failed={false}
        onRetry={vi.fn()}
        historyContent={null}
      >
        Legacy workspace
      </EnterpriseWorkspace>,
    );
    expect(screen.getByText('Legacy workspace')).toBeInTheDocument();
  });
});
