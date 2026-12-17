import type { FleetVehicle } from './fleetSimulationContext';

export type RegistryKind = 'drivers' | 'trucks' | 'cargo';
export interface RegistryRecord {
  id: string;
  code: string;
  name: string;
  detail: string;
  kg: number;
}
export interface RouteAssignment {
  deliveryId: string;
  driverId: string;
  truckId: string;
  cargoId: string;
}
export interface DemoRegistry {
  drivers: RegistryRecord[];
  trucks: RegistryRecord[];
  cargo: RegistryRecord[];
  assignments: RouteAssignment[];
}
export type RegistryError = 'invalid' | 'duplicate' | 'capacity' | 'linked' | 'busy' | 'locked';
export type RegistryResult = { value: DemoRegistry } | { error: RegistryError };
const STORAGE_KEY = 'wj-logistics-demo-registry-v1';
const kinds: RegistryKind[] = ['drivers', 'trucks', 'cargo'];
const names = [
  'Miguel Ortega',
  'Carlos Ruiz',
  'Laura Martín',
  'Diego Navarro',
  'Sofía Vega',
  'Pablo Torres',
];
const products = [
  'Componentes de automoción',
  'Piezas industriales',
  'Equipos electrónicos',
  'Material de embalaje',
  'Textiles',
  'Alimentos envasados',
];
const models = ['Volvo FH', 'Scania R 450', 'MAN TGX', 'Mercedes-Benz Actros'];

export function seedRegistry(vehicles: readonly FleetVehicle[]): DemoRegistry {
  const drivers: RegistryRecord[] = [];
  const trucks: RegistryRecord[] = [];
  const cargo: RegistryRecord[] = [];
  const assignments: RouteAssignment[] = [];
  vehicles.forEach((vehicle, index) => {
    const number = String(index + 1).padStart(3, '0');
    const driverId = 'driver-' + vehicle.id;
    const truckId = 'truck-' + vehicle.id;
    const cargoId = 'cargo-' + vehicle.id;
    drivers.push({
      id: driverId,
      code: 'MOT-' + number,
      name: names[index % names.length]!,
      detail: 'C+E',
      kg: 0,
    });
    trucks.push({
      id: truckId,
      code: 'TR-' + vehicle.reference,
      name: models[index % models.length]!,
      detail: 'WJ-DEMO-' + number,
      kg: 18000,
    });
    cargo.push({
      id: cargoId,
      code: 'CGA-' + (1042 + index),
      name: products[index % products.length]!,
      detail: 'Carga seca',
      kg: 3400 + index * 600,
    });
    assignments.push({ deliveryId: vehicle.id, driverId, truckId, cargoId });
  });
  return { drivers, trucks, cargo, assignments };
}

export function assignmentFor(registry: DemoRegistry, deliveryId: string) {
  const assignment = registry.assignments.find((item) => item.deliveryId === deliveryId);
  return {
    assignment,
    driver: registry.drivers.find((item) => item.id === assignment?.driverId),
    truck: registry.trucks.find((item) => item.id === assignment?.truckId),
    cargo: registry.cargo.find((item) => item.id === assignment?.cargoId),
  };
}

function validRecord(record: RegistryRecord, kind: RegistryKind) {
  return (
    typeof record.id === 'string' &&
    record.id.length > 0 &&
    typeof record.code === 'string' &&
    /^[A-Z0-9][A-Z0-9-]{1,63}$/.test(record.code) &&
    typeof record.name === 'string' &&
    record.name.trim().length >= 2 &&
    record.name.length <= 80 &&
    typeof record.detail === 'string' &&
    record.detail.trim().length > 0 &&
    record.detail.length <= 80 &&
    Number.isSafeInteger(record.kg) &&
    (kind === 'drivers' ? record.kg === 0 : record.kg > 0 && record.kg <= 100000)
  );
}
function linkedId(kind: RegistryKind, assignment: RouteAssignment) {
  return kind === 'drivers'
    ? assignment.driverId
    : kind === 'trucks'
      ? assignment.truckId
      : assignment.cargoId;
}
export function linked(registry: DemoRegistry, kind: RegistryKind, id: string) {
  return registry.assignments.some((assignment) => linkedId(kind, assignment) === id);
}

export function saveRegistryRecord(
  registry: DemoRegistry,
  kind: RegistryKind,
  input: RegistryRecord,
): RegistryResult {
  const record = {
    ...input,
    code: input.code.trim().toUpperCase(),
    name: input.name.trim(),
    detail: input.detail.trim(),
  };
  if (
    !validRecord(record, kind) ||
    (registry[kind].length >= 100 && !registry[kind].some((item) => item.id === record.id))
  )
    return { error: 'invalid' };
  if (registry[kind].some((item) => item.id !== record.id && item.code === record.code))
    return { error: 'duplicate' };
  const next = {
    ...registry,
    [kind]: registry[kind].some((item) => item.id === record.id)
      ? registry[kind].map((item) => (item.id === record.id ? record : item))
      : [...registry[kind], record],
  };
  if (
    next.assignments.some((item) => {
      const { truck, cargo } = assignmentFor(next, item.deliveryId);
      return truck && cargo && cargo.kg > truck.kg;
    })
  )
    return { error: 'capacity' };
  return { value: next };
}

export function removeRegistryRecord(
  registry: DemoRegistry,
  kind: RegistryKind,
  id: string,
): RegistryResult {
  return linked(registry, kind, id)
    ? { error: 'linked' }
    : { value: { ...registry, [kind]: registry[kind].filter((item) => item.id !== id) } };
}

export function assignRoute(
  registry: DemoRegistry,
  vehicles: readonly FleetVehicle[],
  assignment: RouteAssignment,
): RegistryResult {
  if (
    !vehicles.some(
      (vehicle) => vehicle.id === assignment.deliveryId && vehicle.status === 'PLANNED',
    )
  )
    return { error: 'locked' };
  const driver = registry.drivers.find((item) => item.id === assignment.driverId);
  const truck = registry.trucks.find((item) => item.id === assignment.truckId);
  const cargo = registry.cargo.find((item) => item.id === assignment.cargoId);
  if (!driver || !truck || !cargo) return { error: 'invalid' };
  if (cargo.kg > truck.kg) return { error: 'capacity' };
  const other = registry.assignments.filter((item) => item.deliveryId !== assignment.deliveryId);
  if (
    other.some(
      (item) =>
        item.cargoId === assignment.cargoId ||
        (vehicles.some(
          (vehicle) => vehicle.id === item.deliveryId && vehicle.status !== 'DELIVERED',
        ) &&
          (item.driverId === assignment.driverId || item.truckId === assignment.truckId)),
    )
  )
    return { error: 'busy' };
  return { value: { ...registry, assignments: [...other, assignment] } };
}

export function driverRoutes(
  registry: DemoRegistry,
  vehicles: readonly FleetVehicle[],
  driverId: string,
) {
  return vehicles.filter((vehicle) =>
    registry.assignments.some(
      (item) => item.deliveryId === vehicle.id && item.driverId === driverId,
    ),
  );
}

function isRegistry(input: unknown, vehicles: readonly FleetVehicle[]): input is DemoRegistry {
  if (!input || typeof input !== 'object') return false;
  const registry = input as DemoRegistry;
  if (
    !kinds.every(
      (kind) =>
        Array.isArray(registry[kind]) &&
        registry[kind].length <= 100 &&
        registry[kind].every((item) => item && validRecord(item, kind)) &&
        new Set(registry[kind].map((item) => item.id)).size === registry[kind].length &&
        new Set(registry[kind].map((item) => item.code)).size === registry[kind].length,
    )
  )
    return false;
  if (
    !Array.isArray(registry.assignments) ||
    registry.assignments.length !== vehicles.length ||
    new Set(registry.assignments.map((item) => item?.deliveryId)).size !== vehicles.length
  )
    return false;
  return (
    registry.assignments.every(
      (item) =>
        item &&
        vehicles.some((vehicle) => vehicle.id === item.deliveryId) &&
        kinds.every((kind) => registry[kind].some((record) => record.id === linkedId(kind, item))),
    ) &&
    new Set(registry.assignments.map((item) => item.cargoId)).size === registry.assignments.length
  );
}
export function readRegistry(
  workspaceId: string | undefined,
  vehicles: readonly FleetVehicle[],
): DemoRegistry {
  if (workspaceId) {
    try {
      const stored = JSON.parse(sessionStorage.getItem(STORAGE_KEY) ?? 'null') as {
        workspaceId?: unknown;
        registry?: unknown;
      } | null;
      if (stored?.workspaceId === workspaceId && isRegistry(stored.registry, vehicles))
        return stored.registry;
    } catch {
      /* a storage error must not prevent isolated demo use */
    }
  }
  return seedRegistry(vehicles);
}
export function persistRegistry(workspaceId: string, registry: DemoRegistry) {
  try {
    sessionStorage.setItem(STORAGE_KEY, JSON.stringify({ workspaceId, registry }));
  } catch {
    /* session storage is optional */
  }
}
export function clearDemoRegistry() {
  try {
    sessionStorage.removeItem(STORAGE_KEY);
  } catch {
    /* no accessible storage */
  }
}
