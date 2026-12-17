import { describe, expect, it } from 'vitest';
import type { FleetVehicle } from './fleetSimulationContext';
import { selectVehicles } from './enterpriseMetrics';
import { operationsCsv } from './operationsCsv';

const vehicle: FleetVehicle = {
  id: '1',
  reference: 'WJ-1',
  origin: 'Madrid',
  destination: 'Córdoba',
  status: 'IN_TRANSIT',
  progress: 0.5,
  road: {
    destination: 'Córdoba',
    stops: ['Madrid', 'Córdoba'],
    positions: [],
    cumulative: [],
    distanceKm: 400,
  },
};
const headers = [
  'Reference',
  'Origin',
  'Destination',
  'Status',
  'Distance (km)',
  'Progress (%)',
  'ETA (minutes)',
];
describe('operations CSV', () => {
  it('exports the selected records, road distance and calculated progress', () => {
    const matches = selectVehicles(
      [vehicle, { ...vehicle, id: '2', reference: 'WJ-2', destination: 'Granada' }],
      'Córdoba',
      'ALL',
      'reference',
    );
    expect(operationsCsv(headers, matches, (status) => status)).toBe(
      '\uFEFF' +
        headers.map((value) => '"' + value + '"').join(',') +
        '\r\n"WJ-1","Madrid","Córdoba","IN_TRANSIT","400","50","150"\r\n',
    );
  });
  it('escapes spreadsheet formulas and quotation marks', () => {
    const csv = operationsCsv(
      headers,
      [{ ...vehicle, reference: '=1+1', destination: 'A "B"', status: 'PLANNED' }],
      (status) => status,
    );
    expect(csv).toContain('"\'=1+1"');
    expect(csv).toContain('"A ""B"""');
    expect(csv).toMatch(/,""\r\n$/);
  });
});
