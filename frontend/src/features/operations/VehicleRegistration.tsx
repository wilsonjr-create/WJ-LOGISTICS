import { useRef, useState } from 'react';
import type { FormEvent } from 'react';
import type { HttpClient } from '../../shared/api/httpClient';
import type { ReactiveSession } from '../auth/reactiveSession';
import type { Language } from '../institutional/content';
import { ApiError } from '../../shared/api/ApiError';
import { Button } from '../../shared/components/Button';

const types = ['TRUCK', 'SEMI_TRAILER', 'VAN', 'PICKUP', 'CAR', 'MOTORCYCLE'] as const;

const copy = {
  en: {
    title: 'Register vehicle',
    save: 'Add vehicle',
    invalid: 'Please check the vehicle information.',
    expired: 'Session unavailable. Sign in again.',
    duplicate: 'This license plate is already registered.',
    error: 'Registration could not be confirmed. Refresh the fleet before retrying.',
    fields: [
      'License plate',
      'Manufacturer',
      'Model',
      'Manufacturing year',
      'Load capacity (kg)',
      'Mileage (km)',
    ],
    type: 'Vehicle type',
    types: ['Truck', 'Semi-trailer', 'Van', 'Pickup', 'Car', 'Motorcycle'],
  },
  pt: {
    title: 'Cadastrar veículo',
    save: 'Adicionar veículo',
    invalid: 'Verifique os dados do veículo.',
    expired: 'Sessão indisponível. Entre novamente.',
    duplicate: 'Esta placa já está cadastrada.',
    error: 'Cadastro não confirmado. Atualize a frota antes de tentar novamente.',
    fields: [
      'Placa',
      'Fabricante',
      'Modelo',
      'Ano de fabricação',
      'Capacidade de carga (kg)',
      'Quilometragem (km)',
    ],
    type: 'Tipo de veículo',
    types: ['Caminhão', 'Semirreboque', 'Van', 'Picape', 'Carro', 'Motocicleta'],
  },
  es: {
    title: 'Registrar vehículo',
    save: 'Añadir vehículo',
    invalid: 'Comprueba los datos del vehículo.',
    expired: 'Sesión no disponible. Inicia sesión de nuevo.',
    duplicate: 'Esta matrícula ya esta registrada.',
    error: 'Registro no confirmado. Actualiza la flota antes de reintentar.',
    fields: [
      'Matrícula',
      'Fabricante',
      'Modelo',
      'Año de fabricación',
      'Capacidad de carga (kg)',
      'Kilometraje (km)',
    ],
    type: 'Tipo de vehículo',
    types: ['Camión', 'Semirremolque', 'Furgoneta', 'Pickup', 'Coche', 'Motocicleta'],
  },
};

const fields = [
  { name: 'licensePlate', limit: 20, numeric: false },
  { name: 'manufacturer', limit: 100, numeric: false },
  { name: 'model', limit: 100, numeric: false },
  { name: 'manufacturingYear', limit: 0, numeric: true },
  { name: 'loadCapacityKg', limit: 0, numeric: true },
  { name: 'mileage', limit: 0, numeric: true },
] as const;

interface Props {
  client: HttpClient;
  store: ReactiveSession;
  language: Language;
  busy: boolean;
  onCreated: () => void;
}

export function VehicleRegistration({ client, store, language, busy, onCreated }: Props) {
  const text = copy[language];
  const [pending, setPending] = useState(false);
  const [error, setError] = useState('');
  const lock = useRef(false);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (busy || lock.current) return;
    setError('');

    const data = new FormData(event.currentTarget);
    const read = (name: string) => String(data.get(name) ?? '').trim();

    const body = {
      licensePlate: read('licensePlate').toUpperCase(),
      manufacturer: read('manufacturer'),
      model: read('model'),
      manufacturingYear: Number(read('manufacturingYear')),
      type: read('type'),
      loadCapacityKg: Number(read('loadCapacityKg')),
      mileage: Number(read('mileage')),
    };

    if (
      fields.some(({ name }) => !read(name)) ||
      !Number.isSafeInteger(body.manufacturingYear) ||
      body.manufacturingYear < 1900 ||
      body.manufacturingYear > 2147483647 ||
      !Number.isSafeInteger(body.mileage) ||
      body.mileage < 0 ||
      !Number.isFinite(body.loadCapacityKg) ||
      body.loadCapacityKg < 0 ||
      !types.some((type) => type === body.type)
    ) {
      setError('invalid');
      return;
    }

    const accessToken = store.getAccessToken();
    if (!accessToken) {
      setError('expired');
      return;
    }

    lock.current = true;
    setPending(true);

    try {
      await client.request('/api/v1/vehicles', {
        method: 'POST',
        accessToken,
        body,
      });
      onCreated();
    } catch (failure) {
      setError(failure instanceof ApiError && failure.status === 409 ? 'duplicate' : 'error');
    } finally {
      lock.current = false;
      setPending(false);
    }
  }

  return (
    <form aria-label={text.title} onSubmit={submit} className="border-b border-wj-border p-6">
      <h3 className="mb-5 text-lg font-semibold">{text.title}</h3>
      <fieldset disabled={busy || pending} className="grid gap-4 md:grid-cols-2 xl:grid-cols-3">
        {fields.map((field, index) => (
          <label key={field.name} className="grid gap-2 text-sm text-wj-muted">
            {text.fields[index]}
            <input
              name={field.name}
              required
              type={field.numeric ? 'number' : 'text'}
              maxLength={field.numeric ? undefined : field.limit}
              min={field.name === 'manufacturingYear' ? 1900 : 0}
              step={field.name === 'loadCapacityKg' ? 'any' : 1}
              className="rounded-md border border-wj-border bg-wj-background px-4 py-3 text-wj-text"
            />
          </label>
        ))}
        <label className="grid gap-2 text-sm text-wj-muted">
          {text.type}
          <select
            name="type"
            className="rounded-md border border-wj-border bg-wj-background px-4 py-3"
          >
            {types.map((type, index) => (
              <option value={type} key={type}>
                {text.types[index]}
              </option>
            ))}
          </select>
        </label>
        <div className="flex items-end">
          <Button type="submit" loading={pending}>
            {text.save}
          </Button>
        </div>
      </fieldset>
      {error && (
        <p role="alert" className="mt-4 text-wj-critical">
          {text[error as 'invalid' | 'expired' | 'duplicate' | 'error']}
        </p>
      )}
    </form>
  );
}
