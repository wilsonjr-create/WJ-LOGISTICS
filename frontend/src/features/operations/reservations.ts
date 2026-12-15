import type { HttpClient } from '../../shared/api/httpClient';
import type { Language } from '../institutional/content';

const statuses = ['PLANNED', 'IN_TRANSIT', 'COMPLETED', 'CANCELLED'] as const;

interface Assignment {
  id: string;
  reference: string;
  vehicleId: string;
  driverId: string;
  cargoId: string;
  status: (typeof statuses)[number];
  createdAt: string;
}

interface Reservation {
  reference: string;
  status: 'PLANNED' | 'IN_TRANSIT';
}

export interface ReservationIndex {
  vehicles: ReadonlyMap<string, Reservation>;
  drivers: ReadonlyMap<string, Reservation>;
  cargo: ReadonlyMap<string, Reservation>;
}

export const reservationCopy = {
  en: {
    planned: 'Reserved',
    transit: 'In transit',
    managed: 'Managed in Dispatch Center',
    expired: 'License expired',
    conflict: 'Resource conflict. Refresh before retrying.',
  },
  pt: {
    planned: 'Reservado',
    transit: 'Em viagem',
    managed: 'Gerenciado na Central de despacho',
    expired: 'Habilitação vencida',
    conflict: 'Conflito operacional. Atualize antes de tentar novamente.',
  },
  es: {
    planned: 'Reservado',
    transit: 'En tránsito',
    managed: 'Gestionado en el Centro de despacho',
    expired: 'Permiso caducado',
    conflict: 'Conflicto operativo. Actualiza antes de reintentar.',
  },
};

function isAssignment(value: unknown): value is Assignment {
  if (value === null || typeof value !== 'object' || Array.isArray(value)) {
    return false;
  }

  const row = value as Record<string, unknown>;

  return (
    ['id', 'reference', 'vehicleId', 'driverId', 'cargoId'].every((key) => {
      const field = row[key];
      return typeof field === 'string' && field.trim().length > 0;
    }) &&
    statuses.some((status) => status === row.status) &&
    typeof row.createdAt === 'string' &&
    Number.isFinite(Date.parse(row.createdAt))
  );
}

export async function fetchReservations(
  client: HttpClient,
  accessToken: string,
): Promise<ReservationIndex> {
  const response = await client.request('/api/v1/dispatches', { accessToken });

  if (!Array.isArray(response) || !response.every(isAssignment)) {
    throw new Error('Invalid reservation response');
  }

  const vehicles = new Map<string, Reservation>();
  const drivers = new Map<string, Reservation>();
  const cargo = new Map<string, Reservation>();

  for (const dispatch of response) {
    if (dispatch.status !== 'PLANNED' && dispatch.status !== 'IN_TRANSIT') {
      continue;
    }

    if (
      vehicles.has(dispatch.vehicleId) ||
      drivers.has(dispatch.driverId) ||
      cargo.has(dispatch.cargoId)
    ) {
      throw new Error('Conflicting active reservations');
    }

    const reservation: Reservation = {
      reference: dispatch.reference,
      status: dispatch.status,
    };

    vehicles.set(dispatch.vehicleId, reservation);
    drivers.set(dispatch.driverId, reservation);
    cargo.set(dispatch.cargoId, reservation);
  }

  return { vehicles, drivers, cargo };
}

export function reservationLabel(
  language: Language,
  reservation: Reservation | undefined,
  fallback: string,
) {
  if (!reservation) return fallback;

  const text = reservationCopy[language];
  const label = reservation.status === 'PLANNED' ? text.planned : text.transit;

  return `${label} / ${reservation.reference}`;
}

export function businessDay() {
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Europe/Madrid',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).formatToParts(new Date());

  const part = (type: string) => parts.find((value) => value.type === type)?.value ?? '';

  return `${part('year')}-${part('month')}-${part('day')}`;
}
