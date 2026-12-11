import { describe, expect, it } from 'vitest';
import { advanceRouteProgress, positionAlongRoute, spainProjection } from './deliveryMapMath';

describe('delivery map geometry', () => {
  const route = [
    { x: 0, y: 0 },
    { x: 6, y: 0 },
    { x: 6, y: 8 },
  ];

  it('places the vehicle by distance along the route and respects both ends', () => {
    expect(positionAlongRoute(route, 0)).toEqual({ x: 0, y: 0 });
    expect(positionAlongRoute(route, 0.5)).toEqual({ x: 6, y: 1 });
    expect(positionAlongRoute(route, 1)).toEqual({ x: 6, y: 8 });
    expect(positionAlongRoute([], 0.5)).toBeUndefined();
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
