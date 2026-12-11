import type { DemoDelivery } from './demoWorkspace';

function csvCell(value: string) {
  const text = /^[=+@-]/.test(value.trimStart()) ? "'" + value : value;
  return '"' + text.replaceAll('"', '""') + '"';
}

export function serializeDemoHistoryCsv(
  headers: readonly [string, string, string, string],
  deliveries: readonly DemoDelivery[],
  arrivals: ReadonlyMap<string, string | null>,
) {
  const rows = deliveries.map(({ id, reference, origin, destination }) => [
    reference,
    origin,
    destination,
    arrivals.get(id) ?? '',
  ]);
  const lines = [headers, ...rows].map((row) => row.map(csvCell).join(','));
  return '\uFEFF' + lines.join('\r\n') + '\r\n';
}
