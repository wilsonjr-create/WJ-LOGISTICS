export interface DailyDelivery {
  date: string;
  completed: number;
  weightKg: number;
}

export interface AnalyticsSnapshot {
  generatedAt: string;
  timeZone: 'Europe/Madrid';
  fromDate: string;
  toDate: string;
  fleet: {
    total: number;
    nonInactive: number;
    available: number;
    allocated: number;
    utilizationPercent: number;
  };
  drivers: {
    total: number;
    available: number;
    reserved: number;
  };
  dispatches: {
    planned: number;
    inTransit: number;
    completed: number;
    cancelled: number;
  };
  deliveries: {
    completed: number;
    weightKg: number;
    averageDurationSeconds: number | null;
  };
  daily: DailyDelivery[];
}

const DAY_MS = 86400000;

function isRecord(value: unknown): value is Record<string, unknown> {
  return value !== null && typeof value === 'object' && !Array.isArray(value);
}

function nonNegative(value: unknown): value is number {
  return typeof value === 'number' && Number.isFinite(value) && value >= 0;
}

function count(value: unknown): value is number {
  return nonNegative(value) && Number.isSafeInteger(value);
}

function dateOnly(value: unknown): value is string {
  if (typeof value !== 'string' || !/^\d{4}-\d{2}-\d{2}$/.test(value)) {
    return false;
  }

  const date = new Date(`${value}T00:00:00Z`);

  return Number.isFinite(date.getTime()) && date.toISOString().slice(0, 10) === value;
}

export function isAnalyticsSnapshot(value: unknown): value is AnalyticsSnapshot {
  if (!isRecord(value)) return false;

  const { generatedAt, timeZone, fromDate, toDate, fleet, drivers, dispatches, deliveries, daily } =
    value;

  if (
    typeof generatedAt !== 'string' ||
    !Number.isFinite(Date.parse(generatedAt)) ||
    timeZone !== 'Europe/Madrid' ||
    !dateOnly(fromDate) ||
    !dateOnly(toDate) ||
    !isRecord(fleet) ||
    !isRecord(drivers) ||
    !isRecord(dispatches) ||
    !isRecord(deliveries) ||
    !Array.isArray(daily) ||
    daily.length !== 30
  ) {
    return false;
  }

  if (
    !count(fleet.total) ||
    !count(fleet.nonInactive) ||
    !count(fleet.available) ||
    !count(fleet.allocated) ||
    !nonNegative(fleet.utilizationPercent) ||
    fleet.utilizationPercent > 100 ||
    fleet.nonInactive > fleet.total ||
    fleet.available + fleet.allocated > fleet.nonInactive ||
    !count(drivers.total) ||
    !count(drivers.available) ||
    !count(drivers.reserved) ||
    drivers.available + drivers.reserved > drivers.total ||
    !count(dispatches.planned) ||
    !count(dispatches.inTransit) ||
    !count(dispatches.completed) ||
    !count(dispatches.cancelled) ||
    !count(deliveries.completed) ||
    !nonNegative(deliveries.weightKg) ||
    deliveries.completed > dispatches.completed
  ) {
    return false;
  }

  if (
    deliveries.completed === 0
      ? deliveries.averageDurationSeconds !== null || deliveries.weightKg !== 0
      : !nonNegative(deliveries.averageDurationSeconds)
  ) {
    return false;
  }

  const first = Date.parse(`${fromDate}T00:00:00Z`);
  const last = Date.parse(`${toDate}T00:00:00Z`);

  if (last - first !== 29 * DAY_MS) {
    return false;
  }

  if (
    !daily.every(
      (day: unknown, index): day is DailyDelivery =>
        isRecord(day) &&
        dateOnly(day.date) &&
        day.date === new Date(first + index * DAY_MS).toISOString().slice(0, 10) &&
        count(day.completed) &&
        nonNegative(day.weightKg),
    )
  ) {
    return false;
  }

  const completed = daily.reduce((sum, day) => sum + day.completed, 0);
  const weight = daily.reduce((sum, day) => sum + day.weightKg, 0);

  return (
    completed === deliveries.completed &&
    Math.abs(weight - deliveries.weightKg) <= Math.max(0.001, deliveries.weightKg * 1e-12)
  );
}
