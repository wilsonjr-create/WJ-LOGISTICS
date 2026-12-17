import { fireEvent, render, screen, within } from '@testing-library/react';
import { useState } from 'react';
import { describe, expect, it, vi } from 'vitest';
import { DemoFleetMap } from './DemoFleetMap';
import { FleetSimulationContext } from './fleetSimulationContext';
import type { FleetVehicle } from './fleetSimulationContext';

vi.mock('./RoadMapView', () => ({
  default: ({ vehicles }: { vehicles: FleetVehicle[] }) => (
    <div aria-label="Rendered routes">
      {vehicles.map((item) => (
        <p key={item.id}>{item.destination}</p>
      ))}
    </div>
  ),
}));

const vehicle = (
  id: string,
  destination: string,
  status: FleetVehicle['status'],
): FleetVehicle => ({
  id,
  destination,
  origin: 'Madrid',
  reference: 'WJ-' + id,
  status,
  progress: status === 'DELIVERED' ? 1 : status === 'PLANNED' ? 0 : 0.4,
  road: {
    destination,
    stops: ['Madrid', destination],
    positions: [],
    cumulative: [],
    distanceKm: 300,
  },
});
const initial = [
  vehicle('a', 'Valencia', 'IN_TRANSIT'),
  vehicle('b', 'Burgos', 'PLANNED'),
  vehicle('c', 'Granada', 'DELIVERED'),
];

function Harness({
  initialVehicles = initial,
  language = 'en',
}: {
  initialVehicles?: FleetVehicle[];
  language?: 'en' | 'pt' | 'es';
}) {
  const [vehicles, setVehicles] = useState(initialVehicles);
  const [expanded, setExpanded] = useState(false);
  return (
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
        dispatch: vi.fn(),
      }}
    >
      <button
        type="button"
        onClick={() =>
          setVehicles((previous) =>
            previous.map((item) =>
              item.status === 'IN_TRANSIT' ? { ...item, status: 'DELIVERED', progress: 1 } : item,
            ),
          )
        }
      >
        Complete active routes
      </button>
      <DemoFleetMap
        language={language}
        fallback={<p>Empty fleet</p>}
        expanded={expanded}
        onToggleFocus={() => setExpanded((value) => !value)}
      />
    </FleetSimulationContext.Provider>
  );
}

describe('fleet map operational controls', () => {
  it('filters real vehicle routes and restores all without changing fleet status', async () => {
    render(<Harness />);
    const map = await screen.findByLabelText('Rendered routes');
    const filters = screen.getByRole('group', { name: 'Filter routes by status' });
    expect(map).toHaveTextContent('Valencia');
    fireEvent.click(within(filters).getByRole('button', { name: /Planned/ }));
    expect(map).toHaveTextContent('Burgos');
    expect(map).not.toHaveTextContent('Valencia');
    expect(map).not.toHaveTextContent('Granada');
    fireEvent.click(within(filters).getByRole('button', { name: 'All' }));
    expect(map).toHaveTextContent('Valencia');
    expect(map).toHaveTextContent('Granada');
  });

  it('retains the active filter and shows an empty state if its last trip completes', async () => {
    render(<Harness />);
    const map = await screen.findByLabelText('Rendered routes');
    const filters = screen.getByRole('group', { name: 'Filter routes by status' });
    fireEvent.click(within(filters).getByRole('button', { name: /In transit/ }));
    fireEvent.click(screen.getByRole('button', { name: 'Complete active routes' }));
    expect(map).not.toHaveTextContent('Valencia');
    expect(screen.getByText(/No routes match this status/)).toBeInTheDocument();
    expect(within(filters).getByRole('button', { name: /In transit/ })).toHaveAttribute(
      'aria-pressed',
      'true',
    );
    fireEvent.click(within(filters).getByRole('button', { name: 'All' }));
    expect(map).toHaveTextContent('Valencia');
  });

  it('expands and restores the map with localized accessible controls', async () => {
    render(<Harness language="es" />);
    await screen.findByLabelText('Rendered routes');
    fireEvent.click(screen.getByRole('button', { name: 'Ampliar mapa' }));
    const restore = screen.getByRole('button', { name: 'Restaurar vista' });
    expect(restore).toHaveAttribute('aria-pressed', 'true');
    fireEvent.click(restore);
    expect(screen.getByRole('button', { name: 'Ampliar mapa' })).toHaveAttribute(
      'aria-pressed',
      'false',
    );
  });
});
