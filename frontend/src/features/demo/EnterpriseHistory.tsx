import { useRef, useState } from 'react';
import type { Language } from '../institutional/content';
import type { FleetVehicle } from './fleetSimulationContext';
import type { DemoRegistry } from './demoRegistry';
import { assignmentFor } from './demoRegistry';
import { DemoHistoryExportMenu } from './DemoHistoryExportMenu';
import type { HistoryExportFormat } from './DemoHistoryExportMenu';
import { readDemoHistoryFilters, writeDemoHistoryFilters } from './demoHistoryFilters';
import type { DemoHistoryFilters } from './demoHistoryFilters';
import { enterpriseLocale, madridTimeZone } from './enterpriseLocale';
import { EnterpriseMedia } from './EnterpriseMedia';
import { departureFor } from './operationalLog';
import { v8Copy } from './enterpriseV8Copy';
import { registryCopy } from './registryCopy';

function localDay(date: Date) {
  return new Intl.DateTimeFormat('sv-SE', {
    timeZone: madridTimeZone,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).format(date);
}
function normalized(value: string) {
  return value
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLocaleLowerCase()
    .trim();
}
function csvCell(value: string) {
  const safe = /^[=+@-]/.test(value.trimStart()) ? "'" + value : value;
  return '"' + safe.replaceAll('"', '""') + '"';
}
function download(blob: Blob, name: string) {
  const url = URL.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = url;
  anchor.download = name;
  anchor.click();
  window.setTimeout(() => URL.revokeObjectURL(url), 1000);
}

export function EnterpriseHistory({
  registry,
  vehicles,
  completed,
  language,
  workspaceId,
  track,
  openDriver,
}: {
  registry: DemoRegistry;
  vehicles: FleetVehicle[];
  completed: ReadonlyMap<string, string | null>;
  language: Language;
  workspaceId: string;
  track: (id: string) => void;
  openDriver: (id: string) => void;
}) {
  const t = v8Copy[language],
    r = registryCopy[language];
  const [filters, setFilters] = useState(() => readDemoHistoryFilters(workspaceId));
  const [requestedPage, setPage] = useState(1);
  const [pageSize, setPageSize] = useState(10);
  const [exporting, setExporting] = useState(false);
  const [error, setError] = useState(false);
  const exportingRef = useRef(false);
  const { search, arrivalStart, arrivalEnd, newestFirst } = filters;
  const invalid = Boolean(arrivalStart && arrivalEnd && arrivalStart > arrivalEnd);
  const fmt = new Intl.DateTimeFormat(enterpriseLocale(language), {
    timeZone: madridTimeZone,
    dateStyle: 'short',
    timeStyle: 'short',
  });
  const date = (value: string | null | undefined) =>
    value ? fmt.format(new Date(value)) : t.unknown;
  const number = new Intl.NumberFormat(enterpriseLocale(language), { maximumFractionDigits: 0 });
  const rows = invalid
    ? []
    : vehicles
        .filter((vehicle) => {
          if (vehicle.status !== 'DELIVERED') return false;
          const { driver, truck, cargo } = assignmentFor(registry, vehicle.id);
          const query = normalized(
            [
              vehicle.reference,
              vehicle.origin,
              vehicle.destination,
              driver?.name,
              driver?.code,
              truck?.code,
              cargo?.code,
            ].join(' '),
          );
          if (!query.includes(normalized(search))) return false;
          if (!arrivalStart && !arrivalEnd) return true;
          const timestamp = completed.get(vehicle.id);
          if (!timestamp) return false;
          const day = localDay(new Date(timestamp));
          return (!arrivalStart || day >= arrivalStart) && (!arrivalEnd || day <= arrivalEnd);
        })
        .sort((a, b) => {
          const x = completed.get(a.id),
            y = completed.get(b.id);
          if (!x || !y) return x ? -1 : y ? 1 : a.reference.localeCompare(b.reference);
          return (Date.parse(x) - Date.parse(y)) * (newestFirst ? -1 : 1);
        });
  const pages = Math.max(1, Math.ceil(rows.length / pageSize));
  const page = Math.min(requestedPage, pages);
  const headers = [
    t.route,
    r.driver,
    r.truck,
    r.cargo,
    t.departure,
    t.arrival,
    t.km,
    r.status,
    t.view,
  ];
  function update(changes: Partial<DemoHistoryFilters>) {
    const next = { ...filters, ...changes };
    setFilters(next);
    setPage(1);
    writeDemoHistoryFilters(workspaceId, next);
  }
  function period(days: number) {
    if (!days) return update({ arrivalStart: '', arrivalEnd: '' });
    const end = localDay(new Date());
    const start = new Date(end + 'T12:00:00Z');
    start.setUTCDate(start.getUTCDate() - days + 1);
    update({ arrivalStart: start.toISOString().slice(0, 10), arrivalEnd: end });
  }
  async function exportRows(format: HistoryExportFormat) {
    if (!rows.length || exportingRef.current) return;
    exportingRef.current = true;
    setExporting(true);
    setError(false);
    try {
      const legacyHeaders = [
        r.reference,
        language === 'en' ? 'Origin' : language === 'pt' ? 'Origem' : 'Origen',
        language === 'en' ? 'Destination' : 'Destino',
        t.arrival,
      ] as const;
      if (format === 'csv') {
        const body = rows.map((vehicle) => {
          const { driver, truck, cargo } = assignmentFor(registry, vehicle.id);
          return [
            vehicle.reference + ' · ' + vehicle.origin + ' → ' + vehicle.destination,
            driver ? driver.name + ' · ' + driver.code : '',
            truck ? truck.name + ' · ' + truck.detail : '',
            cargo ? cargo.code + ' · ' + cargo.name + ' · ' + cargo.kg + ' kg' : '',
            departureFor(workspaceId, vehicle.id) ?? '',
            completed.get(vehicle.id) ?? '',
            String(Math.round(vehicle.road.distanceKm)),
            t.delivered,
          ];
        });
        const csv =
          '\uFEFF' +
          [headers.slice(0, -1), ...body].map((row) => row.map(csvCell).join(',')).join('\r\n');
        download(new Blob([csv], { type: 'text/csv;charset=utf-8' }), 'wj-deliveries.csv');
      } else if (format === 'pdf') {
        const { createDemoHistoryPdf } = await import('./demoHistoryPdf');
        const pdf = await createDemoHistoryPdf(t.history, legacyHeaders, rows, completed);
        download(new Blob([new Uint8Array(pdf)], { type: 'application/pdf' }), 'wj-deliveries.pdf');
      } else {
        const { createDemoHistoryExcel } = await import('./demoHistoryExcel');
        download(
          await createDemoHistoryExcel(t.history, legacyHeaders, rows, completed),
          'wj-deliveries.xlsx',
        );
      }
    } catch {
      setError(true);
    } finally {
      exportingRef.current = false;
      setExporting(false);
    }
  }
  return (
    <section className="wj-v8-history">
      <p className="wj-e-note">{t.historyHint}</p>
      <div className="wj-v8-history-toolbar">
        <label className="wj-v8-history-search">
          <span>{t.search}</span>
          <input
            type="search"
            value={search}
            placeholder={t.search}
            onChange={(event) => update({ search: event.target.value })}
          />
        </label>
        <div className="wj-v8-period">
          {[
            [0, t.all],
            [1, t.today],
            [7, t.days7],
            [30, t.days30],
          ].map(([days, label]) => (
            <button key={days} type="button" onClick={() => period(Number(days))}>
              {label}
            </button>
          ))}
        </div>
        <label>
          <span>{t.dateFrom}</span>
          <input
            type="date"
            value={arrivalStart}
            max={arrivalEnd || undefined}
            onChange={(event) => update({ arrivalStart: event.target.value })}
          />
        </label>
        <label>
          <span>{t.dateTo}</span>
          <input
            type="date"
            value={arrivalEnd}
            min={arrivalStart || undefined}
            onChange={(event) => update({ arrivalEnd: event.target.value })}
          />
        </label>
        <label>
          <span>{t.sort}</span>
          <select
            value={newestFirst ? 'newest' : 'oldest'}
            onChange={(event) => update({ newestFirst: event.target.value === 'newest' })}
          >
            <option value="newest">{t.newest}</option>
            <option value="oldest">{t.oldest}</option>
          </select>
        </label>
        <button
          type="button"
          onClick={() =>
            update({ search: '', arrivalStart: '', arrivalEnd: '', newestFirst: true })
          }
        >
          {t.reset}
        </button>
        <DemoHistoryExportMenu
          label={t.export}
          busyLabel={t.exporting}
          busy={exporting}
          disabled={!rows.length}
          onExport={(format) => void exportRows(format)}
        />
      </div>
      {error && <p role="alert">{t.exportError}</p>}
      {invalid && <p role="alert">{t.invalidDates}</p>}
      <div className="wj-e-panel wj-v8-history-table">
        <div className="wj-e-table-scroll">
          <table>
            <thead>
              <tr>
                {headers.map((header) => (
                  <th key={header}>{header}</th>
                ))}
              </tr>
            </thead>
            <tbody>
              {rows.slice((page - 1) * pageSize, page * pageSize).map((vehicle) => {
                const { driver, truck, cargo } = assignmentFor(registry, vehicle.id);
                return (
                  <tr key={vehicle.id}>
                    <td>
                      <strong>{vehicle.reference}</strong>
                      <small>
                        {vehicle.origin} → {vehicle.destination}
                      </small>
                    </td>
                    <td>
                      <button
                        type="button"
                        className="wj-v8-history-driver"
                        disabled={!driver}
                        onClick={() => driver && openDriver(driver.id)}
                      >
                        <EnterpriseMedia record={driver} kind="driver" language={language} />
                        <span>
                          <strong>{driver?.name ?? '—'}</strong>
                          <small>{driver?.code}</small>
                        </span>
                      </button>
                    </td>
                    <td>
                      <div className="wj-v8-history-truck">
                        <EnterpriseMedia record={truck} kind="truck" language={language} />
                        <span>{truck?.name}</span>
                        <small>{truck?.detail}</small>
                      </div>
                    </td>
                    <td>
                      <strong>{cargo?.code ?? '—'}</strong>
                      <small>{cargo?.name}</small>
                      <small>{cargo ? number.format(cargo.kg) + ' kg' : ''}</small>
                    </td>
                    <td>{date(departureFor(workspaceId, vehicle.id))}</td>
                    <td>{date(completed.get(vehicle.id))}</td>
                    <td>{number.format(vehicle.road.distanceKm)} km</td>
                    <td>
                      <span className="wj-e-status" data-status="DELIVERED">
                        {t.delivered}
                      </span>
                    </td>
                    <td>
                      <button
                        type="button"
                        className="wj-r-secondary"
                        onClick={() => track(vehicle.id)}
                      >
                        {t.view}
                      </button>
                    </td>
                  </tr>
                );
              })}
              {!rows.length && (
                <tr>
                  <td colSpan={headers.length} className="wj-e-empty">
                    {t.noRows}
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
        <footer className="wj-v8-history-footer">
          <span role="status">
            {t.total}: {rows.length}
          </span>
          <label>
            {t.perPage}{' '}
            <select
              value={pageSize}
              onChange={(event) => {
                setPageSize(Number(event.target.value));
                setPage(1);
              }}
            >
              {[5, 10, 25].map((n) => (
                <option key={n}>{n}</option>
              ))}
            </select>
          </label>
          <button
            type="button"
            aria-label={t.previous}
            disabled={page <= 1}
            onClick={() => setPage(page - 1)}
          >
            ‹
          </button>
          <span>
            {page} / {pages}
          </span>
          <button
            type="button"
            aria-label={t.next}
            disabled={page >= pages}
            onClick={() => setPage(page + 1)}
          >
            ›
          </button>
        </footer>
      </div>
    </section>
  );
}
