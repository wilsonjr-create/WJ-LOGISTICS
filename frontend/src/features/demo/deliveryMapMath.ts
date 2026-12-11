import type { MapPoint } from './demoWorkspace';

export interface CanvasPoint {
  x: number;
  y: number;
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

export function positionAlongRoute(points: readonly CanvasPoint[], progress: number) {
  const segments: { start: CanvasPoint; end: CanvasPoint; length: number }[] = [];
  let start = points[0];
  if (!start) return undefined;

  for (const end of points.slice(1)) {
    segments.push({ start, end, length: Math.hypot(end.x - start.x, end.y - start.y) });
    start = end;
  }

  let distance = segments.reduce((total, segment) => total + segment.length, 0) * progress;
  for (const segment of segments) {
    if (segment.length > 0 && distance <= segment.length) {
      const ratio = distance / segment.length;
      return {
        x: segment.start.x + (segment.end.x - segment.start.x) * ratio,
        y: segment.start.y + (segment.end.y - segment.start.y) * ratio,
      };
    }
    distance -= segment.length;
  }
  return start;
}
