import type { MapPoint } from './demoWorkspace';

export interface CanvasPoint {
  x: number;
  y: number;
}

const radiansPerDegree = Math.PI / 180;
const earthRadiusKm = 6371.0088;
const simulatedSpeedKmh = 80;

export function routeDistances(path: readonly MapPoint[]) {
  const segments: number[] = [];
  let previous: MapPoint | undefined;
  for (const point of path) {
    if (previous) {
      const latitudeDelta = (point.latitude - previous.latitude) * radiansPerDegree;
      const longitudeDelta = (point.longitude - previous.longitude) * radiansPerDegree;
      const haversine =
        Math.sin(latitudeDelta / 2) ** 2 +
        Math.cos(previous.latitude * radiansPerDegree) *
          Math.cos(point.latitude * radiansPerDegree) *
          Math.sin(longitudeDelta / 2) ** 2;
      segments.push(2 * earthRadiusKm * Math.asin(Math.sqrt(Math.min(1, haversine))));
    }
    previous = point;
  }
  return { segments, total: segments.reduce((sum, length) => sum + length, 0) };
}

export function routeTelemetry(totalKm: number, progress: number) {
  const remainingKm = totalKm * (1 - progress);
  return {
    percent: Math.floor(progress * 100),
    remainingKm: Math.ceil(remainingKm),
    remainingMinutes: Math.ceil((remainingKm / simulatedSpeedKmh) * 60),
  };
}

export function advanceRouteProgress(start: number, elapsedMs: number) {
  const fraction = Math.min(elapsedMs / 12_000, 1);
  return start + (1 - start) * fraction;
}

export function spainProjection(width: number, height: number, path: readonly MapPoint[] = []) {
  const west = -10.2;
  const east = 4.8;
  const south = 35.35;
  const north = 44.65;
  const longitudeScale = Math.cos((40 * Math.PI) / 180);
  let scale = Math.min(width / ((east - west) * longitudeScale), height / (north - south));
  let centerLongitude = (west + east) / 2;
  let centerLatitude = (south + north) / 2;

  if (width < 420 && path.length > 1) {
    const longitude = path.map((point) => point.longitude);
    const latitude = path.map((point) => point.latitude);
    const minLongitude = Math.min(...longitude);
    const maxLongitude = Math.max(...longitude);
    const minLatitude = Math.min(...latitude);
    const maxLatitude = Math.max(...latitude);
    const size = Math.max(
      (maxLongitude - minLongitude) * longitudeScale,
      maxLatitude - minLatitude,
    );
    const zoom = Math.min(2.4, 84 / (size * scale));
    if (zoom > 1) {
      scale *= zoom;
      centerLongitude = (minLongitude + maxLongitude) / 2;
      centerLatitude = (minLatitude + maxLatitude) / 2;
    }
  }

  return (longitude: number, latitude: number): CanvasPoint => ({
    x: width / 2 + (longitude - centerLongitude) * scale * longitudeScale,
    y: height / 2 - (latitude - centerLatitude) * scale,
  });
}

export function positionAlongRoute(
  points: readonly CanvasPoint[],
  progress: number,
  distances: ReturnType<typeof routeDistances>,
) {
  let start = points[0];
  if (!start) return undefined;

  let distance = distances.total * progress;
  for (const [index, length] of distances.segments.entries()) {
    const end = points[index + 1];
    if (!end) break;
    if (length > 0 && distance <= length) {
      const ratio = distance / length;
      return {
        x: start.x + (end.x - start.x) * ratio,
        y: start.y + (end.y - start.y) * ratio,
      };
    }
    distance -= length;
    start = end;
  }
  return start;
}
