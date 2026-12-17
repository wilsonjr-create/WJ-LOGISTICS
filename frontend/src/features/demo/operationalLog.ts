const prefix = 'wj-demo-v8-operational:';
export type AlertKind = 'speed' | 'stop' | 'weather';
export interface DriverAlert {
  kind: AlertKind;
  at: string;
  detail: string;
}
interface Operational {
  departures: Record<string, string>;
  alerts: Record<string, DriverAlert[]>;
}
function read(workspaceId: string): Operational {
  try {
    const data = JSON.parse(
      sessionStorage.getItem(prefix + workspaceId) ?? 'null',
    ) as Partial<Operational> | null;
    return { departures: data?.departures ?? {}, alerts: data?.alerts ?? {} };
  } catch {
    return { departures: {}, alerts: {} };
  }
}
function write(workspaceId: string, value: Operational) {
  try {
    sessionStorage.setItem(prefix + workspaceId, JSON.stringify(value));
  } catch {
    /* optional storage */
  }
}
export function rememberDeparture(workspaceId: string, id: string, at = new Date().toISOString()) {
  const value = read(workspaceId);
  if (!value.departures[id])
    write(workspaceId, { ...value, departures: { ...value.departures, [id]: at } });
}
export function departureFor(workspaceId: string | undefined, id: string): string | null {
  if (!workspaceId) return null;
  const at = read(workspaceId).departures[id];
  return typeof at === 'string' && Number.isFinite(Date.parse(at)) ? at : null;
}
export function recordDriverAlert(workspaceId: string, id: string, alert: DriverAlert) {
  const value = read(workspaceId);
  const alerts = [...(Array.isArray(value.alerts[id]) ? value.alerts[id] : []), alert].slice(-30);
  write(workspaceId, { ...value, alerts: { ...value.alerts, [id]: alerts } });
  return alerts;
}
export function driverAlerts(workspaceId: string | undefined, id: string): DriverAlert[] {
  if (!workspaceId) return [];
  const entries = read(workspaceId).alerts[id];
  return Array.isArray(entries)
    ? entries.filter(
        (item) =>
          item &&
          ['speed', 'stop', 'weather'].includes(item.kind) &&
          typeof item.at === 'string' &&
          Number.isFinite(Date.parse(item.at)) &&
          typeof item.detail === 'string',
      )
    : [];
}
export function clearOperationalState(workspaceId?: string) {
  try {
    if (workspaceId) {
      sessionStorage.removeItem(prefix + workspaceId);
      return;
    }
    for (let i = sessionStorage.length - 1; i >= 0; i--) {
      const key = sessionStorage.key(i);
      if (key?.startsWith(prefix)) sessionStorage.removeItem(key);
    }
  } catch {
    /* optional storage */
  }
}
