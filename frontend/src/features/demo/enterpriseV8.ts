import type { FleetVehicle } from './fleetSimulationContext';
import type { RoadRoute, RoadPosition } from './roadGeometry';
import { roadPosition } from './roadGeometry';

// These are scenario waypoints, not municipality boundaries or reverse geocoding.
export const routeCities: Record<string, RoadPosition> = {
  Madrid: [40.4165, -3.70256],
  Tarancón: [40.00851, -3.00731],
  Valencia: [39.47391, -0.37966],
  Guadalajara: [40.63333, -3.16667],
  Zaragoza: [41.65606, -0.87734],
  Bailén: [38.09639, -3.77786],
  Córdoba: [37.89155, -4.77275],
  Soria: [41.76401, -2.46883],
  Pamplona: [42.81687, -1.64323],
  'Aranda de Duero': [41.67041, -3.6892],
  Burgos: [42.34106, -3.70184],
  Jaén: [37.76922, -3.79028],
  Granada: [37.18817, -3.60667],
};
const distance = (a: RoadPosition, b: RoadPosition) =>
  Math.hypot((a[0] - b[0]) * 111, (a[1] - b[1]) * 85);

const knownProgress = new WeakMap<RoadRoute, Map<string, number>>();

export function waypointProgress(road: RoadRoute, city: string): number | null {
  if (city === road.stops[0]) return 0;
  if (city === road.destination) return 1;
  const point = routeCities[city];
  if (!point || !road.distanceKm || !road.positions.length) return null;
  const cached = knownProgress.get(road) ?? new Map<string, number>();
  const known = cached.get(city);
  if (known !== undefined) return known;
  let best = Infinity;
  let index = 0;
  for (let i = 0; i < road.positions.length; i++) {
    const candidate = road.positions[i];
    if (!candidate) continue;
    const d = distance(point, candidate);
    if (d < best) {
      best = d;
      index = i;
    }
  }
  const result = Math.min(1, Math.max(0, (road.cumulative[index] ?? 0) / road.distanceKm));
  cached.set(city, result);
  knownProgress.set(road, cached);
  return result;
}

export function routeLocation(vehicle: FleetVehicle) {
  const { road, progress, status } = vehicle;
  const point = roadPosition(road, progress);
  if (status === 'PLANNED' || progress <= 0.00001)
    return {
      point,
      at: vehicle.origin,
      from: vehicle.origin,
      next: road.stops[1] ?? vehicle.destination,
    };
  if (status === 'DELIVERED' || progress >= 1)
    return { point, at: vehicle.destination, from: vehicle.destination, next: null };
  const waypoints = road.stops
    .flatMap((city) => {
      const part = waypointProgress(road, city);
      return part === null ? [] : [{ city, part }];
    })
    .sort((a, b) => a.part - b.part);
  const previous = waypoints.filter((stop) => stop.part <= progress).at(-1);
  const next = waypoints.find((stop) => stop.part > progress);
  // Only name a waypoint itself if the truck is actually near it.
  const near = waypoints.find((stop) => {
    const location = routeCities[stop.city];
    return location && distance(point, location) <= 3;
  });
  return {
    point,
    at: near?.city ?? null,
    from: previous?.city ?? vehicle.origin,
    next: next?.city ?? vehicle.destination,
  };
}

export function simulatedTravelMinutes(vehicle: FleetVehicle) {
  return Math.round((vehicle.road.distanceKm * vehicle.progress * 60) / 80);
}
