import { useContext, useEffect, useMemo, useRef, useState } from 'react';
import type { ReactNode } from 'react';
import { ControlTowerContext } from './controlTowerContext';
import { FleetSimulationContext } from './fleetSimulationContext';
import type { FleetVehicle } from './fleetSimulationContext';
import { requestDemoDelivery } from './demoWorkspace';
import type { DemoDelivery } from './demoWorkspace';
import { madridRoads, simulatedProgress } from './roadGeometry';
import {
  readDemoFleetProgress,
  saveDemoFleetProgress,
  readDemoFleetSpeed,
  saveDemoFleetSpeed,
} from './demoFleetState';
import type { SimulationSpeed } from './demoFleetState';

interface SimulationSnapshot {
  key: string;
  progress: ReadonlyMap<string, number>;
}

export function FleetSimulationProvider({
  workspaceId,
  deliveries,
  onArrival,
  onSessionLost,
  children,
  onDispatch,
  onRestart,
  onSelect,
  onOverview,
}: {
  workspaceId: string;
  deliveries: readonly DemoDelivery[];
  onArrival: (id: string) => void;
  onSessionLost: () => void;
  onDispatch: (id: string) => void;
  onRestart: () => void;
  onSelect: (id: string) => void;
  onOverview: () => void;
  children: ReactNode;
}) {
  const enabled = useContext(ControlTowerContext);
  const idsKey = deliveries.map(({ id }) => id).join(',');
  const [snapshot, setSnapshot] = useState<SimulationSnapshot>();
  const [error, setError] = useState(false);
  const [attempt, setAttempt] = useState(0);
  const [speed, setSpeed] = useState<SimulationSpeed>(() => readDemoFleetSpeed(workspaceId));
  const [paused, setPaused] = useState(
    () => window.matchMedia?.('(prefers-reduced-motion: reduce)').matches ?? false,
  );
  const reportedArrivals = useRef(new Set<string>());

  useEffect(() => {
    if (!enabled || !idsKey) return;
    const controller = new AbortController();
    const signal = AbortSignal.any([controller.signal, AbortSignal.timeout(15000)]);
    const saved = readDemoFleetProgress(workspaceId);
    Promise.all(
      idsKey.split(',').map(async (id) => {
        const detail = await requestDemoDelivery(workspaceId, id, signal);
        if (detail === null) return null;
        const road = madridRoads.get(detail.delivery.destination);
        if (
          !road ||
          detail.delivery.origin !== 'Madrid' ||
          road.stops.join('‖') !== detail.stops.join('‖')
        ) {
          throw new Error('No verified road for this delivery');
        }
        return [id, Math.max(detail.progress, saved.get(id) ?? 0)] as const;
      }),
    )
      .then((results) => {
        if (controller.signal.aborted) return;
        if (results.some((result) => result === null)) {
          onSessionLost();
          return;
        }
        setSnapshot({
          key: idsKey,
          progress: new Map(results.filter((result) => result !== null)),
        });
      })
      .catch(() => {
        if (!controller.signal.aborted) setError(true);
      });
    return () => controller.abort();
  }, [enabled, workspaceId, idsKey, attempt, onSessionLost]);

  const ready = Boolean(snapshot && snapshot.key === idsKey && idsKey);
  const vehicles: FleetVehicle[] = useMemo(
    () =>
      ready
        ? deliveries.flatMap((delivery) => {
            const road = madridRoads.get(delivery.destination);
            if (!road) return [];
            const progress =
              delivery.status === 'DELIVERED'
                ? 1
                : delivery.status === 'PLANNED'
                  ? 0
                  : (snapshot?.progress.get(delivery.id) ?? 0);
            return [{ ...delivery, road, progress }];
          })
        : [],
    [ready, deliveries, snapshot],
  );
  const activeKey = vehicles
    .filter((v) => v.status === 'IN_TRANSIT' && v.progress < 1)
    .map((v) => v.id)
    .join(',');

  useEffect(() => {
    if (!enabled || paused || !ready || !activeKey) return;
    const ids = activeKey.split(',');
    let last = performance.now();
    const timer = window.setInterval(() => {
      const now = performance.now();
      const delta = Math.min(1000, Math.max(0, now - last)) * speed;
      last = now;
      setSnapshot((previous) => {
        if (!previous || previous.key !== idsKey) return previous;
        const progress = new Map(previous.progress);
        for (const id of ids) {
          progress.set(id, simulatedProgress(progress.get(id) ?? 0, delta));
        }
        return { key: previous.key, progress };
      });
    }, 120);
    return () => window.clearInterval(timer);
  }, [enabled, paused, ready, activeKey, speed, idsKey]);

  useEffect(() => {
    if (enabled && ready && snapshot) saveDemoFleetProgress(workspaceId, snapshot.progress);
  }, [enabled, ready, snapshot, workspaceId]);

  useEffect(() => {
    for (const vehicle of vehicles) {
      if (
        vehicle.status === 'IN_TRANSIT' &&
        vehicle.progress >= 1 &&
        !reportedArrivals.current.has(vehicle.id)
      ) {
        reportedArrivals.current.add(vehicle.id);
        onArrival(vehicle.id);
      }
    }
  }, [vehicles, onArrival]);

  return (
    <FleetSimulationContext.Provider
      value={
        enabled
          ? {
              vehicles,
              ready,
              error,
              paused,
              setPaused,
              speed,
              setSpeed: (next) => {
                saveDemoFleetSpeed(workspaceId, next);
                setSpeed(next);
              },
              retry: () => {
                setError(false);
                setAttempt((previous) => previous + 1);
              },
              dispatch: (id) => {
                if (!vehicles.some((v) => v.id === id && v.status === 'PLANNED')) return;
                onDispatch(id);
                setPaused(false);
              },
              restart: onRestart,
              select: (id) => {
                if (vehicles.some((v) => v.id === id)) onSelect(id);
              },
              overview: onOverview,
            }
          : null
      }
    >
      {children}
    </FleetSimulationContext.Provider>
  );
}
