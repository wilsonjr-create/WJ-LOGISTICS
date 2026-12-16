import { createContext } from 'react';
import type { DemoDelivery } from './demoWorkspace';
import type { SimulationSpeed } from './demoFleetState';
import type { RoadRoute } from './roadGeometry';

export interface FleetVehicle extends DemoDelivery {
  road: RoadRoute;
  progress: number;
}

export interface FleetSimulation {
  vehicles: FleetVehicle[];
  ready: boolean;
  error: boolean;
  paused: boolean;
  setPaused: (paused: boolean) => void;
  retry: () => void;
  speed: SimulationSpeed;
  setSpeed: (speed: SimulationSpeed) => void;
  dispatch: (id: string) => void;
  restart: () => void;
  select: (id: string) => void;
  overview: () => void;
}

export const FleetSimulationContext = createContext<FleetSimulation | null>(null);
