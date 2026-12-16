import raw from './madridRoadRoutes.json';
import type { MapPoint } from './demoWorkspace';
import { routeDistances } from './deliveryMapMath';

export type RoadPosition = [latitude: number, longitude: number];

export interface RoadRoute {
  destination: string;
  stops: readonly string[];
  positions: RoadPosition[];
  cumulative: number[];
  distanceKm: number;
}

export function prepareRoad(
  destination: string,
  stops: readonly string[],
  points: readonly MapPoint[],
): RoadRoute {
  const distances = routeDistances(points);
  const cumulative = [0];
  for (const distance of distances.segments) {
    cumulative.push((cumulative.at(-1) ?? 0) + distance);
  }
  return {
    destination,
    stops,
    positions: points.map(({ latitude, longitude }): RoadPosition => [latitude, longitude]),
    cumulative,
    distanceKm: cumulative.at(-1) ?? 0,
  };
}

export function roadPosition(route: RoadRoute, fraction: number): RoadPosition {
  const first: RoadPosition = route.positions[0] ?? [40.4165, -3.70256];
  const last: RoadPosition = route.positions.at(-1) ?? first;
  if (fraction <= 0 || route.distanceKm <= 0) return first;
  if (fraction >= 1) return last;

  const distance = route.distanceKm * fraction;
  let low = 1;
  let high = route.cumulative.length - 1;
  while (low < high) {
    const middle = Math.floor((low + high) / 2);
    if ((route.cumulative[middle] ?? 0) < distance) low = middle + 1;
    else high = middle;
  }

  const a = route.positions[low - 1] ?? first;
  const b = route.positions[low] ?? last;
  const start = route.cumulative[low - 1] ?? 0;
  const length = (route.cumulative[low] ?? start) - start;
  const weight = length > 0 ? (distance - start) / length : 0;
  return [a[0] + (b[0] - a[0]) * weight, a[1] + (b[1] - a[1]) * weight];
}

export function decodeRoad(encoded: string): MapPoint[] {
  const points: MapPoint[] = [];
  let index = 0;
  let latitude = 0;
  let longitude = 0;
  function delta() {
    let result = 0;
    let factor = 1;
    let byte: number;
    do {
      if (index >= encoded.length || factor > 32 ** 6) throw new Error('Invalid road geometry');
      byte = encoded.charCodeAt(index++) - 63;
      if (byte < 0 || byte > 63) throw new Error('Invalid road coordinate');
      result += (byte & 31) * factor;
      factor *= 32;
    } while (byte >= 32);
    return result % 2 ? -(result + 1) / 2 : result / 2;
  }
  while (index < encoded.length) {
    latitude += delta();
    longitude += delta();
    points.push({ latitude: latitude / 1e6, longitude: longitude / 1e6 });
  }
  return points;
}

export const madridRoads: ReadonlyMap<string, RoadRoute> = new Map(
  raw.routes.map((route) => {
    const points = decodeRoad(route.encoded);
    if (points.length !== route.pointCount) throw new Error('Incomplete road geometry');
    return [route.destination, prepareRoad(route.destination, route.stops, points)];
  }),
);

// Demonstration clock: a complete journey takes 150 seconds, regardless of real route duration.
// The displayed remaining time uses an illustrative 80 km/h average, not live traffic.
export function simulatedProgress(initial: number, elapsedMs: number) {
  return Math.min(1, Math.max(0, initial) + Math.max(0, elapsedMs) / 150_000);
}
