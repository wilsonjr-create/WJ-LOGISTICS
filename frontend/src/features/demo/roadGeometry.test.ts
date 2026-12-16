import { describe, expect, it } from 'vitest';
import { madridRoads, prepareRoad, roadPosition, simulatedProgress } from './roadGeometry';

describe('road geometry', () => {
  it('provides all six Madrid routes with real multi-point geometry', () => {
    expect(madridRoads.size).toBe(6);
    for (const route of madridRoads.values()) {
      expect(route.stops[0]).toBe('Madrid');
      expect(route.stops.at(-1)).toBe(route.destination);
      expect(route.positions.length).toBeGreaterThan(19);
      expect(route.distanceKm).toBeGreaterThan(100);
      expect(roadPosition(route, 0)).toEqual(route.positions[0]);
      expect(roadPosition(route, 1)).toEqual(route.positions.at(-1));
    }
  });

  it('interpolates on segments rather than directly from origin to destination', () => {
    const route = prepareRoad(
      'B',
      ['A', 'B'],
      [
        { latitude: 40, longitude: -3 },
        { latitude: 41, longitude: -3 },
        { latitude: 41, longitude: -2 },
      ],
    );
    const point = roadPosition(route, 0.25);
    expect(point[1]).toBe(-3);
    expect(point[0]).toBeGreaterThan(40);
  });

  it('advances and clamps the shared simulation clock', () => {
    expect(simulatedProgress(0.36, 30_000)).toBeCloseTo(0.56);
    expect(simulatedProgress(0.68, 150_000)).toBe(1);
    expect(simulatedProgress(0.36, -1)).toBe(0.36);
  });
});
