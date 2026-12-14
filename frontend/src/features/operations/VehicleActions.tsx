import { useRef, useState } from 'react';
import type { FormEvent } from 'react';
import type { HttpClient } from '../../shared/api/httpClient';
import type { ReactiveSession } from '../auth/reactiveSession';
import type { Language } from '../institutional/content';
import { Button } from '../../shared/components/Button';

const transitions = {
  AVAILABLE: ['start-trip', 'start-maintenance', 'mark-out-of-service', 'deactivate'],
  IN_TRANSIT: ['finish-trip'],
  IN_MAINTENANCE: ['finish-maintenance'],
  OUT_OF_SERVICE: ['restore-service'],
  INACTIVE: ['reactivate'],
} as const;

type Status = keyof typeof transitions;
type Action = 'mileage' | (typeof transitions)[Status][number];

const labels = {
  en: {
    mileage: 'Update mileage',
    'start-trip': 'Start trip',
    'finish-trip': 'Finish trip',
    'start-maintenance': 'Start maintenance',
    'finish-maintenance': 'Finish maintenance',
    'mark-out-of-service': 'Mark out of service',
    'restore-service': 'Restore service',
    deactivate: 'Deactivate',
    reactivate: 'Reactivate',
    operation: 'Operation',
    apply: 'Apply',
    km: 'New mileage (km)',
    invalid: 'Mileage cannot decrease or contain decimals.',
    expired: 'Session unavailable. Sign in again.',
    failed: 'Operation not confirmed. Refresh the fleet before retrying.',
  },
  pt: {
    mileage: 'Atualizar quilometragem',
    'start-trip': 'Iniciar viagem',
    'finish-trip': 'Finalizar viagem',
    'start-maintenance': 'Iniciar manutenção',
    'finish-maintenance': 'Finalizar manutenção',
    'mark-out-of-service': 'Retirar de serviço',
    'restore-service': 'Restaurar serviço',
    deactivate: 'Desativar',
    reactivate: 'Reativar',
    operation: 'Operação',
    apply: 'Aplicar',
    km: 'Nova quilometragem (km)',
    invalid: 'A quilometragem não pode diminuir ou conter decimais.',
    expired: 'Sessão indisponível. Entre novamente.',
    failed: 'Operação não confirmada. Atualize a frota antes de tentar novamente.',
  },
  es: {
    mileage: 'Actualizar kilometraje',
    'start-trip': 'Iniciar viaje',
    'finish-trip': 'Finalizar viaje',
    'start-maintenance': 'Iniciar mantenimiento',
    'finish-maintenance': 'Finalizar mantenimiento',
    'mark-out-of-service': 'Retirar del servicio',
    'restore-service': 'Restaurar servicio',
    deactivate: 'Desactivar',
    reactivate: 'Reactivar',
    operation: 'Operación',
    apply: 'Aplicar',
    km: 'Nuevo kilometraje (km)',
    invalid: 'El kilometraje no puede disminuir ni contener decimales.',
    expired: 'Sesión no disponible. Inicia sesión de nuevo.',
    failed: 'Operación no confirmada. Actualiza la flota antes de reintentar.',
  },
};

interface Props {
  vehicle: { id: string; mileage: number; status: Status };
  client: HttpClient;
  store: ReactiveSession;
  language: Language;
  busy: boolean;
  onUpdated: () => void;
}

export function VehicleActions({ vehicle, client, store, language, busy, onUpdated }: Props) {
  const text = labels[language];
  const available: Action[] = ['mileage', ...transitions[vehicle.status]];
  const [action, setAction] = useState<Action>('mileage');
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<'invalid' | 'expired' | 'failed' | null>(null);
  const lock = useRef(false);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();

    if (busy || lock.current || error === 'failed' || !available.includes(action)) return;

    setError(null);
    const token = store.getAccessToken();

    if (!token) {
      setError('expired');
      return;
    }

    let body: { mileage: number } | undefined;

    if (action === 'mileage') {
      const raw = String(new FormData(event.currentTarget).get('mileage') ?? '');
      const mileage = Number(raw);

      if (!raw.trim() || !Number.isSafeInteger(mileage) || mileage < vehicle.mileage) {
        setError('invalid');
        return;
      }

      body = { mileage };
    }

    lock.current = true;
    setPending(true);

    try {
      await client.request(`/api/v1/vehicles/${encodeURIComponent(vehicle.id)}/${action}`, {
        method: 'PATCH',
        accessToken: token,
        ...(body === undefined ? {} : { body }),
      });

      onUpdated();
    } catch {
      setError('failed');
    } finally {
      lock.current = false;
      setPending(false);
    }
  }

  return (
    <form onSubmit={submit} aria-label={text.operation} className="min-w-52">
      <fieldset disabled={busy || pending || error === 'failed'} className="grid gap-2">
        <select
          aria-label={text.operation}
          value={action}
          onChange={(event) => {
            setAction(event.target.value as Action);
            setError(null);
          }}
          className="rounded-md border border-wj-border bg-wj-background p-2"
        >
          {available.map((value) => (
            <option key={value} value={value}>
              {text[value]}
            </option>
          ))}
        </select>

        {action === 'mileage' && (
          <input
            aria-label={text.km}
            name="mileage"
            type="number"
            min={vehicle.mileage}
            max={Number.MAX_SAFE_INTEGER}
            step={1}
            defaultValue={vehicle.mileage}
            required
            className="w-full rounded-md border border-wj-border bg-wj-background p-2"
          />
        )}

        <Button type="submit" variant="secondary" loading={pending}>
          {text.apply}
        </Button>
      </fieldset>

      {error && (
        <p role="alert" className="mt-2 text-xs text-wj-critical">
          {text[error]}
        </p>
      )}
    </form>
  );
}
