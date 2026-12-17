import type { DemoDelivery } from './demoWorkspace';
import { clearOperationalState, rememberDeparture } from './operationalLog';

export type SimulationSpeed = 0.5 | 1 | 2 | 4;
const prefix = 'wj-demo-fleet-v1:';

interface FleetState {
  dispatched: string[];
  progress: Record<string, number>;
  speed: SimulationSpeed;
}

function empty(): FleetState {
  return { dispatched: [], progress: {}, speed: 1 };
}

function read(workspaceId: string): FleetState {
  try {
    const raw: unknown = JSON.parse(sessionStorage.getItem(prefix + workspaceId) ?? 'null');
    if (!raw || typeof raw !== 'object') return empty();
    const value = raw as Partial<FleetState>;
    const result = empty();
    if (Array.isArray(value.dispatched)) {
      result.dispatched = value.dispatched.filter((id): id is string => typeof id === 'string');
    }
    if (value.progress && typeof value.progress === 'object') {
      result.progress = Object.fromEntries(
        Object.entries(value.progress).filter(
          ([, progress]) =>
            typeof progress === 'number' &&
            Number.isFinite(progress) &&
            progress >= 0 &&
            progress <= 1,
        ),
      );
    }
    if (value.speed === 0.5 || value.speed === 1 || value.speed === 2 || value.speed === 4) {
      result.speed = value.speed;
    }
    return result;
  } catch {
    return empty();
  }
}

function write(workspaceId: string, state: FleetState) {
  try {
    sessionStorage.setItem(prefix + workspaceId, JSON.stringify(state));
  } catch {
    /* storage unavailable */
  }
}

export function readDemoFleetDispatches(workspaceId: string): ReadonlySet<string> {
  return new Set(read(workspaceId).dispatched);
}

export function rememberDemoFleetDispatch(workspaceId: string, id: string) {
  rememberDeparture(workspaceId, id);
  const state = read(workspaceId);
  state.dispatched = [...new Set([...state.dispatched, id])];
  write(workspaceId, state);
}

export function readDemoFleetProgress(workspaceId: string): ReadonlyMap<string, number> {
  return new Map(Object.entries(read(workspaceId).progress));
}

export function saveDemoFleetProgress(workspaceId: string, progress: ReadonlyMap<string, number>) {
  write(workspaceId, { ...read(workspaceId), progress: Object.fromEntries(progress) });
}

export function readDemoFleetSpeed(workspaceId: string): SimulationSpeed {
  return read(workspaceId).speed;
}

export function saveDemoFleetSpeed(workspaceId: string, speed: SimulationSpeed) {
  write(workspaceId, { ...read(workspaceId), speed });
}

export function clearDemoFleetState(workspaceId?: string) {
  clearOperationalState(workspaceId);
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
    /* storage unavailable */
  }
}

export function simulatedDeliveryStatus(
  status: DemoDelivery['status'],
  dispatched: boolean,
  completed: boolean,
): DemoDelivery['status'] {
  if (status === 'DELIVERED') return status;
  if (status === 'PLANNED' && !dispatched) return status;
  return completed ? 'DELIVERED' : 'IN_TRANSIT';
}
