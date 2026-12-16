import { describe, expect, it } from 'vitest';
import {
  advanceRouteProgress,
  positionAlongRoute,
  routeDistances,
  routeTelemetry,
  spainProjection,
} from './deliveryMapMath';

describe('delivery map geometry', () => {
  const route = [
    { x: 0, y: 0 },
    { x: 6, y: 0 },
    { x: 6, y: 8 },
  ];

  it('places the vehicle by distance along the route and respects both ends', () => {
    const distances = { segments: [2, 4], total: 6 };
    expect(positionAlongRoute(route, 0, distances)).toEqual({ x: 0, y: 0 });
    expect(positionAlongRoute(route, 0.5, distances)).toEqual({ x: 6, y: 2 });
    expect(positionAlongRoute(route, 1, distances)).toEqual({ x: 6, y: 8 });
    expect(positionAlongRoute([], 0.5, distances)).toBeUndefined();
  });

  it('sums distances through the ordered stops and handles a repeated point', () => {
    const first = { longitude: 0, latitude: 0 };
    const stop = { longitude: 1, latitude: 0 };
    const destination = { longitude: 1, latitude: 1 };
    const distances = routeDistances([first, stop, stop, destination]);
    expect(distances.segments[1]).toBe(0);
    expect(distances.total).toBeCloseTo(222.39, 2);
    expect(distances.total).toBeGreaterThan(routeDistances([first, destination]).total);
  });

  it('keeps remaining distance and simulated time positive until arrival', () => {
    expect(routeTelemetry(160, 0)).toEqual({ percent: 0, remainingKm: 160, remainingMinutes: 120 });
    expect(routeTelemetry(160, 0.5)).toEqual({
      percent: 50,
      remainingKm: 80,
      remainingMinutes: 60,
    });
    expect(routeTelemetry(160, 0.999)).toEqual({
      percent: 99,
      remainingKm: 1,
      remainingMinutes: 1,
    });
    expect(routeTelemetry(160, 1)).toEqual({ percent: 100, remainingKm: 0, remainingMinutes: 0 });
  });

  it('advances from the authorized starting position and stops at the destination', () => {
    expect(advanceRouteProgress(0.36, 0)).toBe(0.36);
    expect(advanceRouteProgress(0.36, 6_000)).toBeCloseTo(0.68);
    expect(advanceRouteProgress(0.36, 12_000)).toBe(1);
    expect(advanceRouteProgress(0.68, 20_000)).toBe(1);
  });

  it('projects departures, stops and destinations with north up and east to the right', () => {
    const project = spainProjection(600, 450);
    const madrid = project(-3.70256, 40.4165);
    const valencia = project(-0.37966, 39.47391);
    expect(valencia.x).toBeGreaterThan(madrid.x);
    expect(valencia.y).toBeGreaterThan(madrid.y);
  });

  it('draws a short route at a larger scale on narrow screens', () => {
    const path = [
      { longitude: -4.72353, latitude: 41.65541 },
      { longitude: -3.70184, latitude: 42.34106 },
    ];
    const full = spainProjection(320, 240);
    const local = spainProjection(320, 240, path);
    const fullSpan = full(-3.70184, 42.34106).x - full(-4.72353, 41.65541).x;
    const localSpan = local(-3.70184, 42.34106).x - local(-4.72353, 41.65541).x;
    expect(localSpan).toBeGreaterThan(fullSpan);
  });
});
