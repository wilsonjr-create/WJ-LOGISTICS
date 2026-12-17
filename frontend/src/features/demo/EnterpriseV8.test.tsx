import { fireEvent, render, screen, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { seedRegistry } from './demoRegistry';
import { DriverTrackingCard } from './DriverTrackingCard';
import { EnterpriseHistory } from './EnterpriseHistory';
import { prepareRoad } from './roadGeometry';
import { routeCities } from './enterpriseV8';
import { driverAlerts, rememberDeparture } from './operationalLog';
import type { FleetVehicle } from './fleetSimulationContext';
const road = prepareRoad(
  'Valencia',
  ['Madrid', 'Tarancón', 'Valencia'],
  ['Madrid', 'Tarancón', 'Valencia'].map((city) => {
    const [latitude, longitude] = routeCities[city]!;
    return { latitude, longitude };
  }),
);
const vehicles: FleetVehicle[] = [
  {
    id: 'a',
    reference: 'WJ-a',
    origin: 'Madrid',
    destination: 'Valencia',
    status: 'IN_TRANSIT',
    progress: 0.5,
    road,
  },
  {
    id: 'b',
    reference: 'WJ-b',
    origin: 'Madrid',
    destination: 'Valencia',
    status: 'DELIVERED',
    progress: 1,
    road,
  },
];
const registry = seedRegistry(vehicles);
describe('V8 connected tracking and history', () => {
  beforeEach(() => sessionStorage.clear());
  it('records a driver notice and displays it after remount', () => {
    const props = {
      vehicle: vehicles[0]!,
      registry,
      language: 'pt' as const,
      workspaceId: 'w',
      paused: false,
      close: vi.fn(),
      openDriver: vi.fn(),
    };
    const { unmount } = render(<DriverTrackingCard {...props} />);
    expect(
      screen.getByRole('img', { name: 'Retrato fictício · Miguel Ortega' }),
    ).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Parada obrigatória' }));
    expect(screen.getByText('Aviso registrado na simulação')).toBeInTheDocument();
    expect(driverAlerts('w', 'a')).toHaveLength(1);
    unmount();
    render(<DriverTrackingCard {...props} />);
    expect(screen.getByText(/Solicitação de parada obrigatória/)).toBeInTheDocument();
  });
  it('filters completed journeys by driver, keeps missing times truthful and opens the route', () => {
    rememberDeparture('w', 'b', '2026-12-16T10:00:00Z');
    const track = vi.fn();
    render(
      <EnterpriseHistory
        registry={registry}
        vehicles={vehicles}
        completed={new Map()}
        language="pt"
        workspaceId="w"
        track={track}
        openDriver={vi.fn()}
      />,
    );
    expect(within(screen.getByRole('table')).getAllByRole('row')).toHaveLength(2);
    expect(screen.getByText('Não registrado')).toBeInTheDocument();
    fireEvent.change(screen.getByRole('searchbox'), { target: { value: 'Miguel' } });
    expect(screen.getByText('Nenhuma entrega encontrada.')).toBeInTheDocument();
    fireEvent.change(screen.getByRole('searchbox'), { target: { value: 'Carlos' } });
    fireEvent.click(screen.getByRole('button', { name: 'Ver rota' }));
    expect(track).toHaveBeenCalledWith('b');
  });
});
