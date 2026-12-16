import { describe, expect, it } from 'vitest';
import {
  estimatedMinutes,
  fleetMetrics,
  selectVehicles,
  upcoming,
  simulatedVehicleCode,
} from './enterpriseMetrics';
import type { FleetVehicle } from './fleetSimulationContext';

function vehicle(
  reference: string,
  destination: string,
  progress: number,
  status: FleetVehicle['status'],
): FleetVehicle {
  return {
    id: reference,
    reference,
    origin: 'Madrid',
    destination,
    status,
    progress,
    road: {
      destination,
      stops: ['Madrid', destination],
      positions: [],
      cumulative: [],
      distanceKm: 400,
    },
  };
}
const fleet = [
  vehicle('A', 'Córdoba', 1, 'DELIVERED'),
  vehicle('B', 'Valencia', 0.5, 'IN_TRANSIT'),
  vehicle('C', 'Burgos', 0, 'PLANNED'),
  vehicle('D', 'Pamplona', 0.75, 'IN_TRANSIT'),
];

describe('enterprise operation metrics', () => {
  it('derives live counts, distance and completion from the simulation', () => {
    expect(fleetMetrics(fleet)).toEqual({
      counts: { PLANNED: 1, IN_TRANSIT: 2, DELIVERED: 1 },
      total: 4,
      totalKm: 1600,
      traveledKm: 900,
      remainingKm: 700,
      completion: 0.25,
    });
    expect(fleetMetrics([]).completion).toBe(0);
  });

  it('filters by status, ignores accents and sorts by actual progress', () => {
    expect(selectVehicles(fleet, 'cordoba', 'ALL', 'reference').map((v) => v.reference)).toEqual([
      'A',
    ]);
    expect(
      selectVehicles(fleet, 'madrid', 'IN_TRANSIT', 'progress').map((v) => v.reference),
    ).toEqual(['D', 'B']);
    expect(selectVehicles(fleet, 'unmatched', 'ALL', 'reference')).toEqual([]);
  });

  it('sorts upcoming arrivals, does not invent planned ETAs', () => {
    expect(upcoming(fleet).map((v) => v.reference)).toEqual(['D', 'B']);
    expect(estimatedMinutes(fleet[2]!)).toBeNull();
    expect(estimatedMinutes(fleet[1]!)).toBe(150);
    expect(simulatedVehicleCode('A')).toBe('TR-A');
  });
});
