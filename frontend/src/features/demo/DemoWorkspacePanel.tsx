import { useEffect, useState } from 'react';
import { Button } from '../../shared/components/Button';
import type { Language } from '../institutional/content';
import { requestDemoDeliveries } from './demoWorkspace';
import type { DeliveryStatus, DemoDelivery } from './demoWorkspace';

const copy = {
  en: {
    area: 'Simulation · Spain',
    heading: 'Operations overview',
    deliveries: 'Deliveries',
    loading: 'Loading the delivery scenario…',
    error: 'The delivery scenario could not be loaded.',
    retry: 'Try again',
    status: { PLANNED: 'Planned', IN_TRANSIT: 'In transit', DELIVERED: 'Delivered' },
  },
  pt: {
    area: 'Simulação · Espanha',
    heading: 'Visão operacional',
    deliveries: 'Entregas',
    loading: 'Carregando o cenário de entregas…',
    error: 'Não foi possível carregar o cenário de entregas.',
    retry: 'Tentar novamente',
    status: { PLANNED: 'Planejadas', IN_TRANSIT: 'Em trânsito', DELIVERED: 'Entregues' },
  },
  es: {
    area: 'Simulación · España',
    heading: 'Vista operativa',
    deliveries: 'Entregas',
    loading: 'Cargando el escenario de entregas…',
    error: 'No se pudo cargar el escenario de entregas.',
    retry: 'Reintentar',
    status: { PLANNED: 'Planificadas', IN_TRANSIT: 'En tránsito', DELIVERED: 'Entregadas' },
  },
};

const statusTheme: Record<DeliveryStatus, string> = {
  PLANNED: 'border-wj-border-strong text-wj-silver',
  IN_TRANSIT: 'border-wj-info/50 bg-wj-info/10 text-wj-info',
  DELIVERED: 'border-wj-success/50 bg-wj-success/10 text-wj-success',
};

export function DemoWorkspacePanel({
  workspaceId,
  language,
  onSessionLost,
}: {
  workspaceId: string;
  language: Language;
  onSessionLost: () => void;
}) {
  const text = copy[language];
  const [deliveries, setDeliveries] = useState<DemoDelivery[]>();
  const [failed, setFailed] = useState(false);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    const signal = AbortSignal.any([controller.signal, AbortSignal.timeout(10000)]);
    requestDemoDeliveries(workspaceId, signal)
      .then((items) => {
        if (controller.signal.aborted) return;
        if (items === null) onSessionLost();
        else setDeliveries(items);
      })
      .catch(() => {
        if (!controller.signal.aborted) setFailed(true);
      });
    return () => controller.abort();
  }, [attempt, onSessionLost, workspaceId]);

  return (
    <section aria-labelledby="demo-overview-heading" className="mt-12 max-w-5xl">
      <p className="text-xs font-semibold tracking-wider text-wj-steel uppercase">{text.area}</p>
      <h2 id="demo-overview-heading" className="mt-2 text-3xl font-semibold tracking-tight">
        {text.heading}
      </h2>

      {failed && (
        <div className="mt-5">
          <p role="alert">{text.error}</p>
          <Button
            className="mt-3"
            variant="secondary"
            onClick={() => {
              setFailed(false);
              setAttempt((previous) => previous + 1);
            }}
          >
            {text.retry}
          </Button>
        </div>
      )}
      {!deliveries && !failed && <p className="mt-5 text-wj-muted">{text.loading}</p>}
      {deliveries && (
        <>
          <dl className="mt-6 grid grid-cols-2 gap-3 md:grid-cols-4">
            {[
              [text.deliveries, deliveries.length],
              ...Object.entries(text.status).map(([status, name]) => [
                name,
                deliveries.filter((delivery) => delivery.status === status).length,
              ]),
            ].map(([label, value]) => (
              <div key={label} className="rounded-lg border border-wj-border bg-wj-panel p-4">
                <dt className="text-sm text-wj-muted">{label}</dt>
                <dd className="mt-1 text-3xl font-semibold tabular-nums">{value}</dd>
              </div>
            ))}
          </dl>
          <div className="mt-6 rounded-lg border border-wj-border bg-wj-panel px-4 sm:px-5">
            <h3 className="pt-4 text-lg font-semibold">{text.deliveries}</h3>
            <ul className="mt-1 divide-y divide-wj-border">
              {deliveries.map((delivery) => (
                <li
                  key={delivery.reference}
                  className="flex flex-wrap items-center justify-between gap-3 py-4"
                >
                  <div>
                    <p className="text-xs text-wj-muted">{delivery.reference}</p>
                    <p className="mt-1 text-sm font-medium">
                      {delivery.origin} → {delivery.destination}
                    </p>
                  </div>
                  <span
                    className={`rounded-full border px-3 py-1 text-xs ${statusTheme[delivery.status]}`}
                  >
                    {text.status[delivery.status]}
                  </span>
                </li>
              ))}
            </ul>
          </div>
        </>
      )}
    </section>
  );
}
