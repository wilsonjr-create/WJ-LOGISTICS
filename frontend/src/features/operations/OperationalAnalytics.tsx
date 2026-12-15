import { useEffect, useState } from 'react';
import type { HttpClient } from '../../shared/api/httpClient';
import type { ReactiveSession } from '../auth/reactiveSession';
import type { Language } from '../institutional/content';
import { Button } from '../../shared/components/Button';
import { Panel } from '../../shared/components/Panel';
import { analyticsCopy, analyticsNavigation } from './analyticsCopy';
import { isAnalyticsSnapshot } from './analyticsContract';
import type { AnalyticsSnapshot } from './analyticsContract';

interface Props {
  client: HttpClient;
  store: ReactiveSession;
  language: Language;
  busy: boolean;
}

type Result =
  { revision: number; data: AnalyticsSnapshot } | { revision: number; error: 'error' | 'session' };

interface MetricProps {
  label: string;
  value: string;
  description: string;
}

function Metric({ label, value, description }: MetricProps) {
  return (
    <article
      aria-label={label}
      className="min-w-0 rounded-wj-panel border border-wj-border bg-wj-panel p-5 shadow-wj-panel"
    >
      <div className="mb-5 h-1 w-8 rounded-full bg-wj-steel" aria-hidden="true" />
      <p className="text-sm font-medium text-wj-muted">{label}</p>
      <p className="mt-3 text-3xl font-semibold tracking-tight text-wj-text tabular-nums">
        {value}
      </p>
      <p className="mt-3 text-xs leading-relaxed text-wj-muted">{description}</p>
    </article>
  );
}

export function OperationalAnalytics({ client, store, language, busy }: Props) {
  const text = analyticsCopy[language];
  const locale = language === 'pt' ? 'pt-BR' : language === 'es' ? 'es-ES' : 'en-GB';

  const [revision, setRevision] = useState(0);
  const [result, setResult] = useState<Result | null>(null);

  const current = result?.revision === revision ? result : null;
  const data = current && 'data' in current ? current.data : null;

  useEffect(() => {
    let active = true;

    async function load() {
      try {
        const accessToken = store.getAccessToken();

        if (!accessToken) {
          if (active) setResult({ revision, error: 'session' });
          return;
        }

        const response = await client.request('/api/v1/analytics/operations', {
          accessToken,
        });

        if (!isAnalyticsSnapshot(response)) {
          throw new Error('Invalid operational analytics response');
        }

        if (active) setResult({ revision, data: response });
      } catch {
        if (active) setResult({ revision, error: 'error' });
      }
    }

    void load();

    return () => {
      active = false;
    };
  }, [client, store, revision]);

  const number = (value: number) =>
    new Intl.NumberFormat(locale, { maximumFractionDigits: 3 }).format(value);

  const formatDay = (value: string) =>
    new Intl.DateTimeFormat(locale, {
      dateStyle: 'medium',
      timeZone: 'UTC',
    }).format(new Date(`${value}T00:00:00Z`));

  const period = data ? `${formatDay(data.fromDate)} - ${formatDay(data.toDate)}` : '';

  const dispatchMetrics = data
    ? [
        { label: text.planned, value: data.dispatches.planned },
        { label: text.inTransit, value: data.dispatches.inTransit },
        { label: text.finished, value: data.dispatches.completed },
        { label: text.cancelled, value: data.dispatches.cancelled },
      ]
    : [];

  const dispatchTotal = dispatchMetrics.reduce((sum, item) => sum + item.value, 0);

  const chartMaximum = Math.max(1, ...(data?.daily.map((day) => day.completed) ?? []));

  return (
    <section
      id="analytics-content"
      tabIndex={-1}
      aria-labelledby="analytics-heading"
      aria-busy={current === null}
      className="mt-8 grid gap-6"
    >
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <p className="text-xs font-semibold tracking-[0.18em] text-wj-steel">
            WJ LOGISTICS / ANALYTICS
          </p>
          <h2 id="analytics-heading" className="mt-2 text-2xl font-semibold tracking-tight">
            {analyticsNavigation[language]}
          </h2>
          <p className="mt-2 text-sm text-wj-muted">{text.subtitle}</p>
        </div>

        <Button
          variant="secondary"
          loading={current === null}
          disabled={busy}
          onClick={() => setRevision((value) => value + 1)}
        >
          {text.refresh}
        </Button>
      </div>

      {current === null && (
        <div className="rounded-wj-panel border border-wj-border bg-wj-panel p-8">
          <p role="status" className="text-sm text-wj-muted">
            {text.loading}
          </p>
        </div>
      )}

      {current && 'error' in current && (
        <p
          role="alert"
          className="rounded-wj-panel border border-wj-border bg-wj-panel p-6 text-wj-critical"
        >
          {text[current.error]}
        </p>
      )}

      {data && (
        <>
          <div className="flex flex-wrap justify-between gap-3 rounded-lg border border-wj-border bg-wj-surface p-4 text-xs text-wj-muted">
            <div>
              <p className="font-semibold text-wj-text">{text.period}</p>
              <p className="mt-1">{period}</p>
            </div>

            <div>
              <p className="font-semibold text-wj-text">{text.generated}</p>
              <p className="mt-1">
                {new Intl.DateTimeFormat(locale, {
                  dateStyle: 'short',
                  timeStyle: 'short',
                  timeZone: data.timeZone,
                }).format(new Date(data.generatedAt))}
                {' / '}
                {text.timezone}
              </p>
            </div>
          </div>

          <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
            <Metric
              label={text.availableFleet}
              value={number(data.fleet.available)}
              description={`${text.totalVehicles}: ${number(data.fleet.total)}`}
            />

            <Metric
              label={text.availableDrivers}
              value={number(data.drivers.available)}
              description={`${text.totalDrivers}: ${number(data.drivers.total)}`}
            />

            <Metric
              label={text.completed}
              value={number(data.deliveries.completed)}
              description={text.period}
            />

            <Metric
              label={text.weight}
              value={`${number(data.deliveries.weightKg / 1000)} t`}
              description={`${number(data.deliveries.weightKg)} kg / ${text.period}`}
            />

            <Metric
              label={text.duration}
              value={
                data.deliveries.averageDurationSeconds === null
                  ? '—'
                  : `${number(data.deliveries.averageDurationSeconds / 60)} min`
              }
              description={
                data.deliveries.averageDurationSeconds === null ? text.noDuration : text.period
              }
            />

            <Metric
              label={text.utilization}
              value={`${number(data.fleet.utilizationPercent)}%`}
              description={`${text.allocated}: ${number(data.fleet.allocated)} / ${text.activeFleet}: ${number(data.fleet.nonInactive)}`}
            />
          </div>

          <div className="grid min-w-0 gap-6 2xl:grid-cols-[minmax(0,2fr)_minmax(280px,1fr)]">
            <Panel labelledBy="analytics-history" className="min-w-0 p-5 sm:p-6">
              <h3 id="analytics-history" className="text-lg font-semibold">
                {text.history}
              </h3>

              <p className="mt-2 text-sm text-wj-muted">{text.historyDescription}</p>

              {data.deliveries.completed === 0 && (
                <p className="mt-5 text-sm text-wj-muted">{text.empty}</p>
              )}

              <div className="mt-6 rounded-lg border border-wj-border bg-wj-background p-4">
                <svg
                  aria-hidden="true"
                  viewBox="0 0 600 148"
                  className="h-auto w-full text-wj-steel"
                >
                  {[20, 45, 70, 95, 120].map((y) => (
                    <line
                      key={y}
                      x1={0}
                      x2={600}
                      y1={y}
                      y2={y}
                      stroke="currentColor"
                      strokeOpacity={0.2}
                      strokeDasharray="4 4"
                    />
                  ))}

                  {data.daily.map((day, index) => {
                    const height =
                      day.completed === 0 ? 0 : Math.max(2, (day.completed / chartMaximum) * 100);

                    return (
                      <rect
                        key={day.date}
                        x={5 + index * 20}
                        y={120 - height}
                        width={12}
                        height={height}
                        rx={2}
                        fill="currentColor"
                      >
                        <title>{`${formatDay(day.date)}: ${number(day.completed)}`}</title>
                      </rect>
                    );
                  })}
                </svg>

                <div className="flex justify-between gap-2 text-xs text-wj-muted">
                  <span>{formatDay(data.fromDate)}</span>
                  <span>{formatDay(data.toDate)}</span>
                </div>
              </div>

              <details className="mt-5 rounded-lg border border-wj-border">
                <summary className="cursor-pointer p-4 text-sm font-medium text-wj-text">
                  {text.table}
                </summary>

                <div className="max-h-80 overflow-auto border-t border-wj-border">
                  <table className="w-full text-left text-sm">
                    <caption className="sr-only">{text.history}</caption>

                    <thead className="sticky top-0 bg-wj-surface text-xs text-wj-muted">
                      <tr>
                        <th scope="col" className="p-3">
                          {text.date}
                        </th>
                        <th scope="col" className="p-3 text-right">
                          {text.deliveries}
                        </th>
                        <th scope="col" className="p-3 text-right">
                          {text.weightKg}
                        </th>
                      </tr>
                    </thead>

                    <tbody>
                      {data.daily.map((day) => (
                        <tr key={day.date} className="border-t border-wj-border">
                          <th scope="row" className="p-3 font-normal">
                            {formatDay(day.date)}
                          </th>

                          <td className="p-3 text-right tabular-nums">{number(day.completed)}</td>

                          <td className="p-3 text-right tabular-nums">{number(day.weightKg)}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </details>
            </Panel>

            <Panel labelledBy="analytics-dispatches" className="p-5 sm:p-6">
              <h3 id="analytics-dispatches" className="text-lg font-semibold">
                {text.overview}
              </h3>

              <p className="mt-2 text-sm text-wj-muted">{text.allTime}</p>

              <div className="mt-5 border-b border-wj-border pb-5">
                <p className="text-4xl font-semibold tabular-nums">{number(dispatchTotal)}</p>
              </div>

              <div className="mt-6 grid gap-6">
                {dispatchMetrics.map((metric) => (
                  <div key={metric.label}>
                    <div className="mb-2 flex justify-between gap-3 text-sm">
                      <span className="text-wj-muted">{metric.label}</span>
                      <span className="font-semibold tabular-nums">{number(metric.value)}</span>
                    </div>

                    <div
                      aria-hidden="true"
                      className="h-2 overflow-hidden rounded-full bg-wj-background"
                    >
                      <div
                        className="h-full rounded-full bg-wj-steel"
                        style={{
                          width: `${(metric.value / Math.max(1, dispatchTotal)) * 100}%`,
                        }}
                      />
                    </div>
                  </div>
                ))}
              </div>
            </Panel>
          </div>
        </>
      )}
    </section>
  );
}
