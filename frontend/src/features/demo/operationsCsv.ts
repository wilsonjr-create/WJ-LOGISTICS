import type { FleetVehicle } from './fleetSimulationContext';
import { estimatedMinutes } from './enterpriseMetrics';

export function operationsCsv(
  headers: readonly string[],
  vehicles: readonly FleetVehicle[],
  label: (status: FleetVehicle['status']) => string,
): string {
  const cell = (value: string) => {
    const safe = /^[=+@-]/.test(value.trimStart()) || /^[\t\r\n]/.test(value) ? "'" + value : value;
    return '"' + safe.replaceAll('"', '""') + '"';
  };
  const rows = vehicles.map((vehicle) => [
    vehicle.reference,
    vehicle.origin,
    vehicle.destination,
    label(vehicle.status),
    String(Math.round(vehicle.road.distanceKm)),
    String(Math.floor(vehicle.progress * 100)),
    String(estimatedMinutes(vehicle) ?? ''),
  ]);
  return '\uFEFF' + [headers, ...rows].map((row) => row.map(cell).join(',')).join('\r\n') + '\r\n';
}

export function downloadOperationsCsv(content: string) {
  const url = URL.createObjectURL(new Blob([content], { type: 'text/csv;charset=utf-8' }));
  const link = document.createElement('a');
  link.href = url;
  link.download = 'wj-logistics-operations.csv';
  document.body.appendChild(link);
  try {
    link.click();
  } finally {
    link.remove();
    window.setTimeout(() => URL.revokeObjectURL(url), 0);
  }
}
