import type { FleetVehicle } from './fleetSimulationContext';

export type FilterStatus = 'ALL' | FleetVehicle['status'];
export type FleetSort = 'reference' | 'distance' | 'progress';

export function fleetMetrics(vehicles: readonly FleetVehicle[]) {
  const counts = { PLANNED: 0, IN_TRANSIT: 0, DELIVERED: 0 };
  let totalKm = 0;
  let traveledKm = 0;
  for (const vehicle of vehicles) {
    counts[vehicle.status]++;
    totalKm += vehicle.road.distanceKm;
    traveledKm += vehicle.progress * vehicle.road.distanceKm;
  }
  return {
    counts,
    total: vehicles.length,
    totalKm,
    traveledKm,
    remainingKm: Math.max(0, totalKm - traveledKm),
    completion: vehicles.length ? counts.DELIVERED / vehicles.length : 0,
  };
}

function normalized(value: string) {
  return value
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .trim();
}

export function selectVehicles(
  vehicles: readonly FleetVehicle[],
  query: string,
  status: FilterStatus,
  sort: FleetSort,
): FleetVehicle[] {
  const search = normalized(query);
  return vehicles
    .filter(
      (vehicle) =>
        (status === 'ALL' || vehicle.status === status) &&
        normalized([vehicle.reference, vehicle.origin, vehicle.destination].join(' ')).includes(
          search,
        ),
    )
    .sort(
      (a, b) =>
        (sort === 'distance'
          ? b.road.distanceKm - a.road.distanceKm
          : sort === 'progress'
            ? b.progress - a.progress
            : 0) || a.reference.localeCompare(b.reference),
    );
}

export function remainingKm(vehicle: FleetVehicle) {
  return Math.max(0, vehicle.road.distanceKm * (1 - vehicle.progress));
}

export function estimatedMinutes(vehicle: FleetVehicle): number | null {
  return vehicle.status === 'PLANNED' ? null : Math.ceil((remainingKm(vehicle) * 60) / 80);
}

export function upcoming(vehicles: readonly FleetVehicle[]) {
  return vehicles
    .filter((vehicle) => vehicle.status === 'IN_TRANSIT')
    .sort((a, b) => remainingKm(a) - remainingKm(b));
}

export function simulatedVehicleCode(reference: string) {
  return 'TR-' + reference;
}
