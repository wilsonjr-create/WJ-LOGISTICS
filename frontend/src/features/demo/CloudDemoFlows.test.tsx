import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { useContext } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { DriverTrackingCard } from './DriverTrackingCard';
import { EnterpriseHistory } from './EnterpriseHistory';
import { FleetSimulationProvider } from './FleetSimulationProvider';
import { ControlTowerContext } from './controlTowerContext';
import { FleetSimulationContext } from './fleetSimulationContext';
import type { FleetVehicle } from './fleetSimulationContext';
import { madridRoads } from './roadGeometry';
import { seedRegistry } from './demoRegistry';
import { driverAlerts, rememberDeparture } from './operationalLog';
import { readDemoFleetProgress, readDemoFleetSpeed, saveDemoFleetProgress } from './demoFleetState';
import { requestDemoDelivery } from './demoWorkspace';
import { readDemoHistoryFilters } from './demoHistoryFilters';
import { createDemoHistoryPdf } from './demoHistoryPdf';
import { createDemoHistoryExcel } from './demoHistoryExcel';

vi.mock('./demoWorkspace', async (original) => ({
  ...(await original<typeof import('./demoWorkspace')>()),
  requestDemoDelivery: vi.fn(),
}));
vi.mock('./demoHistoryPdf', () => ({ createDemoHistoryPdf: vi.fn() }));
vi.mock('./demoHistoryExcel', () => ({ createDemoHistoryExcel: vi.fn() }));

const road = madridRoads.get('Valencia')!;
function vehicle(
  id: string,
  status: FleetVehicle['status'] = 'DELIVERED',
  progress = 1,
): FleetVehicle {
  return {
    id,
    reference: 'WJ-' + id,
    origin: 'Madrid',
    destination: road.destination,
    status,
    progress,
    road,
  };
}
const fleet = [vehicle('a', 'IN_TRANSIT', 0.45), vehicle('b', 'PLANNED', 0), vehicle('c')];
const workspaceId = 'cloud-flow-test';

beforeEach(() => {
  sessionStorage.clear();
  vi.clearAllMocks();
});
afterEach(() => {
  vi.unstubAllGlobals();
  vi.useRealTimers();
});

describe('cloud demo driver notices', () => {
  function props(item = fleet[0]!) {
    return {
      vehicle: item,
      registry: seedRegistry(fleet),
      workspaceId,
      language: 'en' as const,
      paused: false,
      close: vi.fn(),
      openDriver: vi.fn(),
    };
  }

  it('records speed and current-weather notices, navigates to the profile and closes the card', async () => {
    const fetchWeather = vi.fn().mockResolvedValue(
      new Response(
        JSON.stringify({
          current_units: { temperature_2m: '°C' },
          current: {
            temperature_2m: 18.4,
            weather_code: 61,
            is_day: 1,
            time: new Date().toISOString().slice(0, 16),
          },
        }),
        { status: 200 },
      ),
    );
    vi.stubGlobal('fetch', fetchWeather);
    const p = props();
    render(<DriverTrackingCard {...p} />);
    expect(screen.getByText('80 km/h')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Speed' }));
    expect(driverAlerts(workspaceId, 'a')).toEqual([expect.objectContaining({ kind: 'speed' })]);
    fireEvent.click(screen.getByRole('button', { name: 'Next-city weather' }));
    await waitFor(() => expect(driverAlerts(workspaceId, 'a')).toHaveLength(2));
    expect(driverAlerts(workspaceId, 'a')[1]).toMatchObject({
      kind: 'weather',
      detail: expect.stringContaining('18°C · Rain'),
    });
    expect(fetchWeather).toHaveBeenCalledWith(
      expect.stringContaining('https://api.open-meteo.com/v1/forecast?'),
      expect.objectContaining({ credentials: 'omit' }),
    );
    fireEvent.click(screen.getByRole('button', { name: 'Driver profile' }));
    expect(p.openDriver).toHaveBeenCalledWith(p.registry.drivers[0]!.id);
    fireEvent.click(screen.getByRole('button', { name: 'Close card' }));
    expect(p.close).toHaveBeenCalledOnce();
  });

  it('rejects unavailable and stale weather readings instead of inventing a notice', async () => {
    const fetchWeather = vi
      .fn()
      .mockResolvedValueOnce(new Response(null, { status: 503 }))
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({
            current_units: { temperature_2m: '°C' },
            current: { temperature_2m: 17, weather_code: 0, is_day: 1, time: '2020-01-01T12:00' },
          }),
          { status: 200 },
        ),
      );
    vi.stubGlobal('fetch', fetchWeather);
    render(<DriverTrackingCard {...props()} />);
    for (let i = 0; i < 2; i++) {
      fireEvent.click(screen.getByRole('button', { name: 'Next-city weather' }));
      await waitFor(() =>
        expect(screen.getByRole('button', { name: 'Next-city weather' })).toBeEnabled(),
      );
      expect(screen.getByText('Current conditions unavailable')).toBeInTheDocument();
    }
    expect(driverAlerts(workspaceId, 'a')).toHaveLength(0);
    expect(fetchWeather).toHaveBeenCalledTimes(2);
  });

  it('disables notices on planned or completed journeys and displays zero speed when paused', () => {
    const p = props();
    const { rerender } = render(<DriverTrackingCard {...p} paused />);
    expect(screen.getByText('0 km/h')).toBeInTheDocument();
    for (const item of fleet.slice(1)) {
      rerender(<DriverTrackingCard {...p} vehicle={item} />);
      expect(screen.getByRole('button', { name: 'Speed' })).toBeDisabled();
      expect(screen.getByRole('button', { name: 'Mandatory stop' })).toBeDisabled();
      expect(screen.getByRole('button', { name: 'Next-city weather' })).toBeDisabled();
    }
    expect(driverAlerts(workspaceId, 'a')).toHaveLength(0);
  });
});

describe('cloud demo delivery history', () => {
  const completedVehicles = Array.from({ length: 7 }, (_, i) => vehicle('history-' + i));
  const historyFleet = [...completedVehicles, vehicle('moving', 'IN_TRANSIT', 0.4)];
  const registry = seedRegistry(historyFleet);
  const completed = new Map<string, string | null>(
    completedVehicles.map((v, i) => [
      v.id,
      i === 6 ? null : new Date(Date.UTC(2026, 11, 10 + i, 12)).toISOString(),
    ]),
  );
  function history() {
    const track = vi.fn(),
      openDriver = vi.fn();
    const result = render(
      <EnterpriseHistory
        registry={registry}
        vehicles={historyFleet}
        completed={completed}
        language="en"
        workspaceId={workspaceId}
        track={track}
        openDriver={openDriver}
      />,
    );
    return { track, openDriver, ...result };
  }
  function displayedRefs() {
    return within(screen.getByRole('table'))
      .getAllByRole('row')
      .slice(1)
      .map((row) => within(row).getAllByRole('cell')[0]!.textContent);
  }
  it('sorts known dates, paginates, opens driver detail, filters by date and resets persistent filters', () => {
    const { openDriver, track } = history();
    expect(displayedRefs()[0]).toContain('WJ-history-5');
    expect(displayedRefs().at(-1)).toContain('WJ-history-6');
    fireEvent.change(screen.getByLabelText('Sort by arrival'), { target: { value: 'oldest' } });
    expect(displayedRefs()[0]).toContain('WJ-history-0');
    fireEvent.change(screen.getByLabelText('Rows per page'), { target: { value: '5' } });
    expect(displayedRefs()).toHaveLength(5);
    fireEvent.click(screen.getByRole('button', { name: 'Next page' }));
    expect(displayedRefs()).toHaveLength(2);
    fireEvent.click(screen.getByRole('button', { name: 'Previous page' }));
    const row = within(screen.getByRole('table')).getAllByRole('row')[1]!;
    fireEvent.click(within(row).getByRole('button', { name: /Miguel Ortega/ }));
    expect(openDriver).toHaveBeenCalledWith(registry.drivers[0]!.id);
    fireEvent.click(within(row).getByRole('button', { name: 'View route' }));
    expect(track).toHaveBeenCalledWith('history-0');
    fireEvent.change(screen.getByLabelText('Start date'), { target: { value: '2026-12-12' } });
    fireEvent.change(screen.getByLabelText('End date'), { target: { value: '2026-12-13' } });
    expect(displayedRefs()).toHaveLength(2);
    expect(readDemoHistoryFilters(workspaceId)).toMatchObject({
      arrivalStart: '2026-12-12',
      arrivalEnd: '2026-12-13',
    });
    fireEvent.change(screen.getByLabelText('End date'), { target: { value: '2026-12-11' } });
    expect(screen.getByRole('alert')).toHaveTextContent('Invalid period.');
    expect(screen.getByRole('button', { name: 'Export' })).toBeDisabled();
    fireEvent.click(screen.getByRole('button', { name: 'Clear filters' }));
    expect(screen.queryByRole('alert')).toBeNull();
    fireEvent.click(screen.getByRole('button', { name: '7 days' }));
    expect(readDemoHistoryFilters(workspaceId).arrivalStart).not.toBe('');
    fireEvent.click(screen.getByRole('button', { name: 'All periods' }));
    expect(readDemoHistoryFilters(workspaceId).arrivalStart).toBe('');
  });

  it('exports the selected results as CSV, PDF and Excel, and reports download failures', async () => {
    const download = vi.fn().mockReturnValue('blob:history-export');
    const revoke = vi.fn();
    const NativeUrl = URL;
    vi.stubGlobal(
      'URL',
      class extends NativeUrl {
        static createObjectURL = download;
        static revokeObjectURL = revoke;
      },
    );
    const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {});
    vi.mocked(createDemoHistoryPdf).mockResolvedValue(new Uint8Array([37, 80, 68, 70]));
    vi.mocked(createDemoHistoryExcel).mockResolvedValue(new Blob(['workbook']));
    rememberDeparture(workspaceId, 'history-0', '2026-12-10T08:00:00Z');
    history();
    fireEvent.change(screen.getByRole('searchbox'), { target: { value: 'WJ-history-0' } });
    for (const [i, format] of ['CSV', 'PDF', 'Excel (.xlsx)'].entries()) {
      fireEvent.click(screen.getByRole('button', { name: 'Export' }));
      fireEvent.click(screen.getByRole('menuitem', { name: format }));
      await waitFor(() => expect(download).toHaveBeenCalledTimes(i + 1));
      await waitFor(() => expect(screen.getByRole('button', { name: 'Export' })).toBeEnabled());
    }
    expect(click).toHaveBeenCalledTimes(3);
    expect(createDemoHistoryPdf).toHaveBeenCalledWith(
      'Delivery history',
      expect.any(Array),
      [completedVehicles[0]],
      completed,
    );
    expect(createDemoHistoryExcel).toHaveBeenCalledWith(
      'Delivery history',
      expect.any(Array),
      [completedVehicles[0]],
      completed,
    );
    vi.mocked(createDemoHistoryPdf).mockRejectedValueOnce(new Error('pdf unavailable'));
    fireEvent.click(screen.getByRole('button', { name: 'Export' }));
    fireEvent.click(screen.getByRole('menuitem', { name: 'PDF' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Export failed.');
    await waitFor(() => expect(revoke).toHaveBeenCalledTimes(3), { timeout: 2200 });
  });
});

describe('cloud demo fleet simulation provider', () => {
  function Probe() {
    const value = useContext(FleetSimulationContext);
    if (!value) return <p>Disabled</p>;
    return (
      <>
        <p>{value.error ? 'Error' : value.ready ? 'Ready' : 'Loading'}</p>
        <p>Speed: {value.speed}</p>
        <p>{value.paused ? 'Paused' : 'Running'}</p>
        {value.vehicles.map((v) => (
          <p key={v.id}>
            {v.id}: {v.progress.toFixed(4)}
          </p>
        ))}
        <button onClick={() => value.setSpeed(4)}>Fast</button>
        <button onClick={() => value.setPaused(!value.paused)}>Toggle</button>
        <button onClick={value.retry}>Retry</button>
        <button onClick={() => value.dispatch('b')}>Dispatch b</button>
        <button onClick={() => value.dispatch('a')}>Dispatch a</button>
        <button onClick={() => value.select('a')}>Select a</button>
        <button onClick={() => value.select('missing')}>Select missing</button>
        <button onClick={value.restart}>Restart</button>
        <button onClick={value.overview}>Overview</button>
      </>
    );
  }
  function setup(enabled = true) {
    const callbacks = {
      onArrival: vi.fn(),
      onSessionLost: vi.fn(),
      onDispatch: vi.fn(),
      onRestart: vi.fn(),
      onSelect: vi.fn(),
      onOverview: vi.fn(),
    };
    const result = render(
      <ControlTowerContext.Provider value={enabled}>
        <FleetSimulationProvider workspaceId={workspaceId} deliveries={fleet} {...callbacks}>
          <Probe />
        </FleetSimulationProvider>
      </ControlTowerContext.Provider>,
    );
    return { ...callbacks, ...result };
  }
  function reply(progress = 0.3) {
    vi.mocked(requestDemoDelivery).mockImplementation(async (_workspace, id) => ({
      delivery: fleet.find((v) => v.id === id)!,
      stops: [...road.stops],
      path: [],
      progress,
    }));
  }
  it('restores progress, persists speed, pauses, dispatches only planned routes and navigates', async () => {
    reply();
    saveDemoFleetProgress(workspaceId, new Map([['a', 0.6]]));
    const callbacks = setup();
    expect(await screen.findByText('Ready')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Toggle' }));
    expect(screen.getByText('Paused')).toBeInTheDocument();
    expect(readDemoFleetProgress(workspaceId).get('a')).toBeGreaterThanOrEqual(0.6);
    expect(screen.getByText('b: 0.0000')).toBeInTheDocument();
    expect(screen.getByText('c: 1.0000')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Fast' }));
    expect(readDemoFleetSpeed(workspaceId)).toBe(4);
    fireEvent.click(screen.getByRole('button', { name: 'Dispatch a' }));
    expect(callbacks.onDispatch).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole('button', { name: 'Dispatch b' }));
    expect(callbacks.onDispatch).toHaveBeenCalledWith('b');
    expect(screen.getByText('Running')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Select missing' }));
    expect(callbacks.onSelect).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole('button', { name: 'Select a' }));
    expect(callbacks.onSelect).toHaveBeenCalledWith('a');
    fireEvent.click(screen.getByRole('button', { name: 'Restart' }));
    fireEvent.click(screen.getByRole('button', { name: 'Overview' }));
    expect(callbacks.onRestart).toHaveBeenCalledOnce();
    expect(callbacks.onOverview).toHaveBeenCalledOnce();
    await waitFor(() => expect(readDemoFleetProgress(workspaceId).get('a')).toBeGreaterThan(0.6), {
      timeout: 1000,
    });
  });
  it('reports arrivals exactly once at the simulated finish', async () => {
    reply(0.999);
    const callbacks = setup();
    await screen.findByText('Ready');
    await waitFor(() => expect(callbacks.onArrival).toHaveBeenCalledWith('a'), { timeout: 1500 });
    await act(async () => {
      await new Promise((resolve) => setTimeout(resolve, 250));
    });
    expect(callbacks.onArrival).toHaveBeenCalledTimes(1);
  });
  it('rejects mismatched route waypoints, retries, and detects expired sessions', async () => {
    vi.mocked(requestDemoDelivery).mockImplementation(async (_workspace, id) => ({
      delivery: fleet.find((v) => v.id === id)!,
      stops: ['Madrid', 'Wrong'],
      path: [],
      progress: 0.3,
    }));
    const callbacks = setup();
    expect(await screen.findByText('Error')).toBeInTheDocument();
    reply();
    fireEvent.click(screen.getByRole('button', { name: 'Retry' }));
    expect(await screen.findByText('Ready')).toBeInTheDocument();
    callbacks.unmount();
    vi.mocked(requestDemoDelivery).mockResolvedValue(null);
    const lost = setup();
    await waitFor(() => expect(lost.onSessionLost).toHaveBeenCalledOnce());
  });
  it('does not request deliveries outside the enabled demo', () => {
    setup(false);
    expect(screen.getByText('Disabled')).toBeInTheDocument();
    expect(requestDemoDelivery).not.toHaveBeenCalled();
  });
});
