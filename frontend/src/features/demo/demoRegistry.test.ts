import { describe, expect, it } from 'vitest';
import type { FleetVehicle } from './fleetSimulationContext';
import {
  assignmentFor,
  assignRoute,
  clearDemoRegistry,
  driverRoutes,
  persistRegistry,
  readRegistry,
  removeRegistryRecord,
  saveRegistryRecord,
  seedRegistry,
} from './demoRegistry';
const vehicle = (id: string, status: FleetVehicle['status']): FleetVehicle => ({
  id,
  reference: 'WJ-' + id.toUpperCase(),
  origin: 'Madrid',
  destination: 'Burgos',
  status,
  progress: status === 'DELIVERED' ? 1 : 0,
  road: {
    destination: 'Burgos',
    stops: ['Madrid', 'Burgos'],
    positions: [],
    cumulative: [],
    distanceKm: 245,
  },
});
const vehicles = [vehicle('a', 'IN_TRANSIT'), vehicle('b', 'PLANNED'), vehicle('c', 'DELIVERED')];
const driver = { id: 'new-driver', code: 'MOT-999', name: 'Test Driver', detail: 'C+E', kg: 0 };
describe('session registry', () => {
  it('assigns one fictional driver, truck and cargo to every API delivery', () => {
    const registry = seedRegistry(vehicles);
    expect(registry.assignments).toHaveLength(3);
    expect(assignmentFor(registry, 'a').driver?.name).toBe('Miguel Ortega');
    expect(driverRoutes(registry, vehicles, 'driver-a')).toHaveLength(1);
  });
  it('stores only the matching session and clears on exit', () => {
    const base = seedRegistry(vehicles);
    const result = saveRegistryRecord(base, 'drivers', driver);
    if ('error' in result) throw Error(result.error);
    persistRegistry('one', result.value);
    expect(readRegistry('one', vehicles).drivers).toHaveLength(4);
    expect(readRegistry('two', vehicles).drivers).toHaveLength(3);
    clearDemoRegistry();
    expect(readRegistry('one', vehicles).drivers).toHaveLength(3);
  });
  it('rejects duplicate codes and deletion of assigned records', () => {
    const registry = seedRegistry(vehicles);
    expect(saveRegistryRecord(registry, 'drivers', { ...driver, code: 'MOT-001' })).toEqual({
      error: 'duplicate',
    });
    expect(removeRegistryRecord(registry, 'trucks', 'truck-a')).toEqual({ error: 'linked' });
  });
  it('rejects incompatible weight, busy drivers, and in-transit reassignment', () => {
    const registry = seedRegistry(vehicles);
    const plan = registry.assignments[1]!;
    expect(assignRoute(registry, vehicles, { ...plan, driverId: 'driver-a' })).toEqual({
      error: 'busy',
    });
    expect(assignRoute(registry, vehicles, { ...plan, deliveryId: 'a' })).toEqual({
      error: 'locked',
    });
    expect(saveRegistryRecord(registry, 'trucks', { ...registry.trucks[1]!, kg: 1 })).toEqual({
      error: 'capacity',
    });
  });
  it('allows an available driver to take a new planned route while preserving completed journeys', () => {
    const registry = seedRegistry(vehicles);
    const result = assignRoute(registry, vehicles, {
      ...registry.assignments[1]!,
      driverId: 'driver-c',
    });
    if ('error' in result) throw Error(result.error);
    expect(driverRoutes(result.value, vehicles, 'driver-c').map((item) => item.id)).toEqual([
      'b',
      'c',
    ]);
    expect(assignmentFor(result.value, 'c').cargo?.id).toBe('cargo-c');
  });
});
