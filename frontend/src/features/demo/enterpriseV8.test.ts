import { describe, expect, it, beforeEach } from 'vitest';
import { prepareRoad } from './roadGeometry';
import { routeCities, routeLocation, waypointProgress } from './enterpriseV8';
import {
  clearOperationalState,
  departureFor,
  driverAlerts,
  recordDriverAlert,
  rememberDeparture,
} from './operationalLog';
import { clearDemoFleetState, rememberDemoFleetDispatch } from './demoFleetState';
import type { FleetVehicle } from './fleetSimulationContext';

const points = ['Madrid', 'Tarancón', 'Valencia'].map((city) => {
  const [latitude, longitude] = routeCities[city]!;
  return { latitude, longitude };
});
const road = prepareRoad('Valencia', ['Madrid', 'Tarancón', 'Valencia'], points);
const vehicle: FleetVehicle = {
  id: 'a',
  reference: 'WJ-a',
  origin: 'Madrid',
  destination: 'Valencia',
  status: 'IN_TRANSIT',
  progress: 0.5,
  road,
};

describe('route location and session notices', () => {
  beforeEach(() => sessionStorage.clear());
  it('separates a moving truck from the fixed Madrid hub and restores its waypoint after reload', () => {
    const progress = waypointProgress(road, 'Tarancón')!;
    expect(routeLocation({ ...vehicle, progress: 0 }).at).toBe('Madrid');
    expect(routeLocation({ ...vehicle, progress }).at).toBe('Tarancón');
    expect(routeLocation({ ...vehicle, progress: (progress + 1) / 2 })).toMatchObject({
      at: null,
      from: 'Tarancón',
      next: 'Valencia',
    });
    expect(routeLocation({ ...vehicle, progress: 1, status: 'DELIVERED' }).at).toBe('Valencia');
    expect(
      routeLocation(JSON.parse(JSON.stringify({ ...vehicle, progress })) as FleetVehicle).at,
    ).toBe('Tarancón');
  });
  it('records real dispatch events without inventing prior timestamps, isolates and clears state', () => {
    expect(departureFor('a', 'a')).toBeNull();
    rememberDeparture('a', 'a', '2026-12-17T00:00:00Z');
    rememberDemoFleetDispatch('a', 'a');
    expect(departureFor('a', 'a')).toBe('2026-12-17T00:00:00Z');
    recordDriverAlert('a', 'a', { kind: 'stop', at: '2026-12-17T00:01:00Z', detail: 'Stop' });
    expect(driverAlerts('a', 'a')).toHaveLength(1);
    expect(driverAlerts('b', 'a')).toHaveLength(0);
    expect(departureFor('b', 'a')).toBeNull();
    clearDemoFleetState('a');
    expect(departureFor('a', 'a')).toBeNull();
    expect(driverAlerts('a', 'a')).toHaveLength(0);
    rememberDeparture('b', 'a');
    clearOperationalState();
    expect(departureFor('b', 'a')).toBeNull();
  });
});
