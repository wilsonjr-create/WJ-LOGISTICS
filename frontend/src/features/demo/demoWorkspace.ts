import { fetchDemo } from './demoSession';

const deliveryStatuses = ['PLANNED', 'IN_TRANSIT', 'DELIVERED'] as const;
const deliveryId = /^[a-f\d]{8}(?:-[a-f\d]{4}){3}-[a-f\d]{12}$/;
const workspacePath = '/api/demo/v1/workspace';
const completionStorageKey = 'wj-logistics-demo-completions-v1';

export type DeliveryStatus = (typeof deliveryStatuses)[number];

export interface DemoDelivery {
  id: string;
  reference: string;
  origin: string;
  destination: string;
  status: DeliveryStatus;
}

export interface DemoDeliveryDetail {
  delivery: DemoDelivery;
  stops: string[];
  path: MapPoint[];
  progress: number;
}

export interface MapPoint {
  longitude: number;
  latitude: number;
}

export function readDemoCompletions(workspaceId: string): Map<string, string | null> {
  try {
    const stored = JSON.parse(sessionStorage.getItem(completionStorageKey) ?? 'null') as {
      workspaceId?: unknown;
      deliveryIds?: unknown;
      arrivalTimes?: Record<string, unknown>;
    } | null;
    if (stored?.workspaceId === workspaceId && Array.isArray(stored.deliveryIds)) {
      const ids = stored.deliveryIds.filter(
        (id: unknown): id is string => typeof id === 'string' && deliveryId.test(id),
      );
      return new Map(
        ids.map((id) => {
          const time = stored.arrivalTimes?.[id];
          const arrival = typeof time === 'string' ? Date.parse(time) : NaN;
          return [id, Number.isFinite(arrival) ? new Date(arrival).toISOString() : null];
        }),
      );
    }
  } catch {
    // The visitor can still complete deliveries when browser storage is unavailable.
  }
  return new Map();
}

export function rememberDemoCompletion(workspaceId: string, id: string, arrivedAt: string) {
  try {
    const completions = readDemoCompletions(workspaceId);
    if (completions.has(id)) return;
    completions.set(id, arrivedAt);
    sessionStorage.setItem(
      completionStorageKey,
      JSON.stringify({
        workspaceId,
        deliveryIds: [...completions.keys()],
        arrivalTimes: Object.fromEntries(completions),
      }),
    );
  } catch {
    // The open page keeps the simulated status in memory.
  }
}

export function clearDemoCompletions() {
  try {
    sessionStorage.removeItem(completionStorageKey);
  } catch {
    // The workspace check also prevents restoration in a later session.
  }
}

function isDelivery(value: unknown): value is DemoDelivery {
  if (!value || typeof value !== 'object') return false;
  const delivery = value as Partial<DemoDelivery>;
  return (
    typeof delivery.id === 'string' &&
    deliveryId.test(delivery.id) &&
    typeof delivery.reference === 'string' &&
    typeof delivery.origin === 'string' &&
    typeof delivery.destination === 'string' &&
    deliveryStatuses.some((status) => status === delivery.status)
  );
}

function isMapPoint(value: unknown): value is MapPoint {
  if (!value || typeof value !== 'object') return false;
  const { longitude, latitude } = value as Partial<MapPoint>;
  return (
    typeof longitude === 'number' &&
    longitude >= -180 &&
    longitude <= 180 &&
    typeof latitude === 'number' &&
    latitude >= -90 &&
    latitude <= 90
  );
}

export async function requestDemoDeliveries(
  workspaceId: string,
  signal: AbortSignal,
): Promise<DemoDelivery[] | null> {
  const response = await fetchDemo(workspacePath, 'GET', signal);
  if (response.status === 401) return null;
  const body = (await readDemoJson(response)) as {
    workspaceId?: unknown;
    deliveries?: unknown;
  } | null;
  if (body?.workspaceId !== workspaceId || !Array.isArray(body.deliveries)) {
    throw new Error('Invalid demo workspace response');
  }
  const deliveries: unknown[] = body.deliveries;
  if (!deliveries.every(isDelivery)) throw new Error('Invalid demo deliveries');
  return deliveries;
}

export async function requestDemoDelivery(
  workspaceId: string,
  id: string,
  signal: AbortSignal,
): Promise<DemoDeliveryDetail | null> {
  if (!deliveryId.test(id)) throw new Error('Invalid demo delivery ID');
  const response = await fetchDemo(`${workspacePath}/deliveries/${id}`, 'GET', signal);
  if (response.status === 401) return null;

  const body = (await readDemoJson(response)) as {
    workspaceId?: unknown;
    delivery?: unknown;
    stops?: unknown;
    path?: unknown;
    progress?: unknown;
  } | null;
  if (
    body?.workspaceId !== workspaceId ||
    !isDelivery(body.delivery) ||
    body.delivery.id !== id ||
    !Array.isArray(body.stops) ||
    !body.stops.every((city: unknown): city is string => typeof city === 'string') ||
    body.stops[0] !== body.delivery.origin ||
    body.stops.at(-1) !== body.delivery.destination ||
    !Array.isArray(body.path) ||
    body.path.length < 2 ||
    body.path.length !== body.stops.length ||
    !body.path.every(isMapPoint) ||
    typeof body.progress !== 'number' ||
    !Number.isFinite(body.progress) ||
    body.progress < 0 ||
    body.progress > 1
  ) {
    throw new Error('Invalid demo delivery details');
  }
  return { delivery: body.delivery, stops: body.stops, path: body.path, progress: body.progress };
}

async function readDemoJson(response: Response): Promise<unknown> {
  if (
    response.status !== 200 ||
    response.headers.get('Content-Type')?.split(';')[0]?.trim() !== 'application/json'
  ) {
    throw new Error('Demo workspace request failed');
  }
  return (await response.json()) as unknown;
}
