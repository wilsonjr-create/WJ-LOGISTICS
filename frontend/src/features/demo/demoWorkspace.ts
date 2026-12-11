import { fetchDemo } from './demoSession';

const deliveryStatuses = ['PLANNED', 'IN_TRANSIT', 'DELIVERED'] as const;

export type DeliveryStatus = (typeof deliveryStatuses)[number];

export interface DemoDelivery {
  reference: string;
  origin: string;
  destination: string;
  status: DeliveryStatus;
}

function isDelivery(value: unknown): value is DemoDelivery {
  if (!value || typeof value !== 'object') return false;
  const delivery = value as Partial<DemoDelivery>;
  return (
    typeof delivery.reference === 'string' &&
    typeof delivery.origin === 'string' &&
    typeof delivery.destination === 'string' &&
    deliveryStatuses.some((status) => status === delivery.status)
  );
}

export async function requestDemoDeliveries(
  workspaceId: string,
  signal: AbortSignal,
): Promise<DemoDelivery[] | null> {
  const response = await fetchDemo('/api/demo/v1/workspace', 'GET', signal);
  if (response.status === 401) return null;
  if (
    response.status !== 200 ||
    response.headers.get('Content-Type')?.split(';')[0]?.trim() !== 'application/json'
  ) {
    throw new Error('Demo workspace request failed');
  }

  const body = (await response.json()) as { workspaceId?: unknown; deliveries?: unknown } | null;
  if (body?.workspaceId !== workspaceId || !Array.isArray(body.deliveries)) {
    throw new Error('Invalid demo workspace response');
  }
  const deliveries: unknown[] = body.deliveries;
  if (!deliveries.every(isDelivery)) throw new Error('Invalid demo deliveries');
  return deliveries;
}
