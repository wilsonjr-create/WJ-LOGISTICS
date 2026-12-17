import { useState } from 'react';
import { fireEvent, render, screen, within } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { EnterpriseRegistryPage, DriverAnalysis } from './EnterpriseRegistry';
import { seedRegistry } from './demoRegistry';
import type { FleetVehicle } from './fleetSimulationContext';
const vehicles: FleetVehicle[] = [
  {
    id: '1',
    reference: 'WJ-01',
    status: 'PLANNED',
    origin: 'Madrid',
    destination: 'Valencia',
    progress: 0,
    road: {
      destination: 'Valencia',
      stops: ['Madrid', 'Valencia'],
      positions: [],
      cumulative: [],
      distanceKm: 356,
    },
  },
];
function Harness() {
  const [registry, setRegistry] = useState(() => seedRegistry(vehicles));
  const [page, setPage] = useState<'drivers' | 'trucks' | 'cargo' | 'profile'>('drivers');
  const [selected, setSelected] = useState<string>();
  return (
    <>
      <nav>
        {(['drivers', 'trucks', 'cargo', 'profile'] as const).map((item) => (
          <button key={item} onClick={() => setPage(item)}>
            {item}
          </button>
        ))}
      </nav>
      {page === 'profile' ? (
        <DriverAnalysis
          registry={registry}
          vehicles={vehicles}
          language="en"
          selected={selected}
          selectDriver={setSelected}
          track={vi.fn()}
        />
      ) : (
        <EnterpriseRegistryPage
          key={page}
          kind={page}
          registry={registry}
          vehicles={vehicles}
          language="en"
          update={setRegistry}
          openDriver={(id) => {
            setSelected(id);
            setPage('profile');
          }}
        />
      )}
    </>
  );
}
describe('registration and assignment UI', () => {
  it('creates a driver, assigns a planned route and opens that driver’s actual journey', () => {
    render(<Harness />);
    fireEvent.click(screen.getByRole('button', { name: 'New record' }));
    fireEvent.change(screen.getByLabelText('Code'), { target: { value: 'MOT-900' } });
    fireEvent.change(screen.getByLabelText('Driver name'), { target: { value: 'Demo Driver' } });
    fireEvent.change(screen.getByLabelText('Licence category'), { target: { value: 'C+E' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save' }));
    expect(screen.getByText('Record saved.')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'cargo' }));
    fireEvent.change(screen.getByLabelText('Select a planned delivery'), {
      target: { value: '1' },
    });
    const driver = screen.getByLabelText('Driver') as HTMLSelectElement;
    const option = within(driver).getByRole('option', {
      name: 'MOT-900 · Demo Driver',
    }) as HTMLOptionElement;
    fireEvent.change(driver, { target: { value: option.value } });
    fireEvent.click(screen.getByRole('button', { name: 'Save assignment' }));
    expect(screen.getByText('Assignment saved.')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'drivers' }));
    const row = screen.getByText('Demo Driver').closest('tr')!;
    fireEvent.click(within(row).getByRole('button', { name: 'View driver profile' }));
    expect(screen.getByRole('heading', { name: 'Demo Driver' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Madrid → Valencia' })).toBeInTheDocument();
    expect(
      within(
        screen.getByRole('heading', { name: 'Madrid → Valencia' }).closest('section')!,
      ).getByText(/CGA-1042/),
    ).toBeInTheDocument();
  });
});
