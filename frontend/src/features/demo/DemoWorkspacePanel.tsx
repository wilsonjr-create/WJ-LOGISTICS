import { EnterpriseWorkspace } from './EnterpriseWorkspace';
import { FleetDeliveryTelemetry } from './FleetDeliveryTelemetry';
import {
  clearDemoFleetState,
  readDemoFleetDispatches,
  rememberDemoFleetDispatch,
  simulatedDeliveryStatus,
} from './demoFleetState';
import { DemoFleetMap } from './DemoFleetMap';
import { FleetSimulationProvider } from './FleetSimulationProvider';
import { DemoHubMap } from './DemoHubMap';
import { useCallback, useEffect, useRef, useState } from 'react';
import type { KeyboardEvent } from 'react';
import { Button } from '../../shared/components/Button';
import type { Language } from '../institutional/content';
import { DemoDeliveryMap, DemoSpainMap } from './DemoDeliveryMap';
import { DemoHistoryExportMenu } from './DemoHistoryExportMenu';
import type { HistoryExportFormat } from './DemoHistoryExportMenu';
import { serializeDemoHistoryCsv } from './demoHistoryCsv';
import {
  getDemoArrivalPeriod,
  readDemoHistoryFilters,
  writeDemoHistoryFilters,
} from './demoHistoryFilters';
import type { DemoHistoryCriteria, DemoHistoryFilters } from './demoHistoryFilters';
import {
  clearDemoCompletions,
  readDemoCompletions,
  rememberDemoCompletion,
  requestDemoDeliveries,
  requestDemoDelivery,
} from './demoWorkspace';
import type { DeliveryStatus, DemoDelivery, DemoDeliveryDetail } from './demoWorkspace';

const copy = {
  en: {
    heading: 'Operations overview',
    map: 'Operations map',
    mapHint: 'Select a delivery to view its route.',
    deliveries: 'Deliveries',
    loading: 'Loading the delivery scenario…',
    error: 'The delivery scenario could not be loaded.',
    retry: 'Try again',
    openRoute: 'View route',
    closeRoute: 'Close route',
    route: 'Simulated route',
    routeLoading: 'Loading the route…',
    routeError: 'The delivery route could not be opened.',
    statusLabel: 'Status',
    status: { PLANNED: 'Planned', IN_TRANSIT: 'In transit', DELIVERED: 'Delivered' },
    plannedTotal: 'Planned',
    deliveredTotal: 'Delivered',
    history: 'Completed delivery history',
    historySearch: 'Search by delivery code or destination city',
    historySort: 'Sort by arrival',
    appliedSearch: 'Search',
    noSearch: 'No search',
    appliedSort: 'Sort order',
    historyResults: 'Results',
    showHistoryFilters: 'Expand filters',
    hideHistoryFilters: 'Collapse filters',
    newestFirst: 'Newest first',
    oldestFirst: 'Oldest first',
    historyCount: (count: number) =>
      `${count} ${count === 1 ? 'delivery found' : 'deliveries found'}`,
    exportMenu: 'Export',
    exportingHistory: 'Exporting…',
    historyExcelName: 'delivery-history.xlsx',
    excelExportFailed: 'The Excel file could not be generated. Try again.',
    historyPdfName: 'delivery-history.pdf',
    pdfExportFailed: 'The PDF could not be generated. Try again.',
    historyCsvName: 'delivery-history.csv',
    historyExportHeaders: ['Code', 'Origin', 'Destination', 'Arrival (UTC)'] as const,
    arrivalPeriod: 'Arrival period',
    arrivalShortcuts: { 1: 'Today', 7: 'Last 7 days', 30: 'Last 30 days' },
    appliedPeriod: 'Applied period',
    customPeriod: 'Custom',
    noPeriod: 'No period filter',
    periodFrom: (date: string) => `From ${date}`,
    periodThrough: (date: string) => `Through ${date}`,
    periodBetween: (start: string, end: string) => `From ${start} to ${end}`,
    arrivalStart: 'Start date',
    arrivalEnd: 'End date',
    clearSearch: 'Clear search',
    clearPeriod: 'Clear period',
    clearFilters: 'Clear filters',
    restoreSort: 'Restore default sort',
    restoreDefaults: 'Restore default filters',
    undoRestoreDefaults: 'Undo',
    redoRestoreDefaults: 'Redo',
    invalidPeriod: 'The end date must be on or after the start date.',
    arrivedAt: 'Arrival',
    arrivalUnrecorded: 'Arrival time not recorded',
  },
  pt: {
    heading: 'Visão operacional',
    map: 'Mapa da operação',
    mapHint: 'Selecione uma entrega para ver a rota.',
    deliveries: 'Entregas',
    loading: 'Carregando o cenário de entregas…',
    error: 'Não foi possível carregar o cenário de entregas.',
    retry: 'Tentar novamente',
    openRoute: 'Ver rota',
    closeRoute: 'Fechar rota',
    route: 'Rota simulada',
    routeLoading: 'Carregando a rota…',
    routeError: 'Não foi possível abrir a rota da entrega.',
    statusLabel: 'Status',
    status: { PLANNED: 'Planejada', IN_TRANSIT: 'Em trânsito', DELIVERED: 'Entregue' },
    plannedTotal: 'Planejadas',
    deliveredTotal: 'Entregues',
    history: 'Histórico de entregas concluídas',
    historySearch: 'Buscar por código ou cidade de destino',
    historySort: 'Ordenar por chegada',
    appliedSearch: 'Busca',
    noSearch: 'Sem busca',
    appliedSort: 'Ordenação',
    historyResults: 'Resultados',
    showHistoryFilters: 'Expandir filtros',
    hideHistoryFilters: 'Recolher filtros',
    newestFirst: 'Mais recentes primeiro',
    oldestFirst: 'Mais antigas primeiro',
    historyCount: (count: number) =>
      `${count} ${count === 1 ? 'entrega encontrada' : 'entregas encontradas'}`,
    exportMenu: 'Exportar',
    exportingHistory: 'Exportando…',
    historyExcelName: 'historico-de-entregas.xlsx',
    excelExportFailed: 'Não foi possível gerar a planilha. Tente novamente.',
    historyPdfName: 'historico-de-entregas.pdf',
    pdfExportFailed: 'Não foi possível gerar o PDF. Tente novamente.',
    historyCsvName: 'historico-de-entregas.csv',
    historyExportHeaders: ['Código', 'Origem', 'Destino', 'Chegada (UTC)'] as const,
    arrivalPeriod: 'Período de chegada',
    arrivalShortcuts: { 1: 'Hoje', 7: 'Últimos 7 dias', 30: 'Últimos 30 dias' },
    appliedPeriod: 'Período aplicado',
    customPeriod: 'Personalizado',
    noPeriod: 'Sem filtro de período',
    periodFrom: (date: string) => `A partir de ${date}`,
    periodThrough: (date: string) => `Até ${date}`,
    periodBetween: (start: string, end: string) => `De ${start} a ${end}`,
    arrivalStart: 'Data inicial',
    arrivalEnd: 'Data final',
    clearSearch: 'Limpar busca',
    clearPeriod: 'Limpar período',
    clearFilters: 'Limpar filtros',
    restoreSort: 'Restaurar ordenação padrão',
    restoreDefaults: 'Restaurar filtros padrão',
    undoRestoreDefaults: 'Desfazer',
    redoRestoreDefaults: 'Refazer',
    invalidPeriod: 'A data final deve ser igual ou posterior à data inicial.',
    arrivedAt: 'Chegada',
    arrivalUnrecorded: 'Horário de chegada não registrado',
  },
  es: {
    heading: 'Vista operativa',
    map: 'Mapa de operaciones',
    mapHint: 'Selecciona una entrega para ver su ruta.',
    deliveries: 'Entregas',
    loading: 'Cargando el escenario de entregas…',
    error: 'No se pudo cargar el escenario de entregas.',
    retry: 'Reintentar',
    openRoute: 'Ver ruta',
    closeRoute: 'Cerrar ruta',
    route: 'Ruta simulada',
    routeLoading: 'Cargando la ruta…',
    routeError: 'No se pudo abrir la ruta de la entrega.',
    statusLabel: 'Estado',
    status: { PLANNED: 'Planificada', IN_TRANSIT: 'En tránsito', DELIVERED: 'Entregada' },
    plannedTotal: 'Planificadas',
    deliveredTotal: 'Entregadas',
    history: 'Historial de entregas completadas',
    historySearch: 'Buscar por código o ciudad de destino',
    historySort: 'Ordenar por llegada',
    appliedSearch: 'Búsqueda',
    noSearch: 'Sin búsqueda',
    appliedSort: 'Orden',
    historyResults: 'Resultados',
    showHistoryFilters: 'Expandir filtros',
    hideHistoryFilters: 'Contraer filtros',
    newestFirst: 'Más recientes primero',
    oldestFirst: 'Más antiguas primero',
    historyCount: (count: number) =>
      `${count} ${count === 1 ? 'entrega encontrada' : 'entregas encontradas'}`,
    exportMenu: 'Exportar',
    exportingHistory: 'Exportando…',
    historyExcelName: 'historial-de-entregas.xlsx',
    excelExportFailed: 'No se pudo generar la hoja de Excel. Inténtalo de nuevo.',
    historyPdfName: 'historial-de-entregas.pdf',
    pdfExportFailed: 'No se pudo generar el PDF. Inténtalo de nuevo.',
    historyCsvName: 'historial-de-entregas.csv',
    historyExportHeaders: ['Código', 'Origen', 'Destino', 'Llegada (UTC)'] as const,
    arrivalPeriod: 'Período de llegada',
    arrivalShortcuts: { 1: 'Hoy', 7: 'Últimos 7 días', 30: 'Últimos 30 días' },
    appliedPeriod: 'Período aplicado',
    customPeriod: 'Personalizado',
    noPeriod: 'Sin filtro de período',
    periodFrom: (date: string) => `A partir del ${date}`,
    periodThrough: (date: string) => `Hasta el ${date}`,
    periodBetween: (start: string, end: string) => `Del ${start} al ${end}`,
    arrivalStart: 'Fecha inicial',
    arrivalEnd: 'Fecha final',
    clearSearch: 'Borrar búsqueda',
    clearPeriod: 'Borrar período',
    clearFilters: 'Borrar filtros',
    restoreSort: 'Restaurar orden predeterminado',
    restoreDefaults: 'Restaurar filtros predeterminados',
    undoRestoreDefaults: 'Deshacer',
    redoRestoreDefaults: 'Rehacer',
    invalidPeriod: 'La fecha final debe ser igual o posterior a la fecha inicial.',
    arrivedAt: 'Llegada',
    arrivalUnrecorded: 'Hora de llegada sin registrar',
  },
};

const statusTheme: Record<DeliveryStatus, string> = {
  PLANNED: 'border-wj-border-strong text-wj-silver',
  IN_TRANSIT: 'border-wj-info/50 bg-wj-info/10 text-wj-info',
  DELIVERED: 'border-wj-success/50 bg-wj-success/10 text-wj-success',
};

type DeliveryList = 'deliveries' | 'history';
type HistoryDocument = Exclude<HistoryExportFormat, 'csv'>;

const arrivalShortcuts = [1, 7, 30] as const;
const emptyArrivalPeriod = { arrivalStart: '', arrivalEnd: '' };

const historyInputClass =
  'mt-2 min-h-11 w-full rounded-md border border-wj-border bg-wj-background px-3 py-2 text-sm focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-wj-steel';

function normalizeSearch(value: string) {
  return value.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase().trim();
}

function localArrivalDay(timestamp: string) {
  const date = new Date(timestamp);
  return date.getFullYear() * 10_000 + (date.getMonth() + 1) * 100 + date.getDate();
}

function describeArrivalPeriod(start: string, end: string, language: Language) {
  const text = copy[language];
  if (!start && !end) return text.noPeriod;

  const formatter = new Intl.DateTimeFormat(language === 'pt' ? 'pt-BR' : language, {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    timeZone: 'UTC',
  });
  function formatDate(value: string) {
    const year = Number(value.slice(0, -6));
    const month = Number(value.slice(-5, -3));
    const day = Number(value.slice(-2));
    const date = new Date(0);
    date.setUTCFullYear(year, month - 1, day);
    return Number.isFinite(date.getTime()) ? formatter.format(date) : value;
  }

  if (!start) return text.periodThrough(formatDate(end));
  if (!end) return text.periodFrom(formatDate(start));
  return start === end ? formatDate(start) : text.periodBetween(formatDate(start), formatDate(end));
}

function downloadHistory(blob: Blob, fileName: string) {
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = fileName;
  document.body.appendChild(link);
  link.click();
  link.remove();
  window.setTimeout(() => URL.revokeObjectURL(url), 1000);
}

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
  const summaryStatus = {
    ...text.status,
    PLANNED: text.plannedTotal,
    DELIVERED: text.deliveredTotal,
  };
  const [scenario, setScenario] = useState<DemoDelivery[]>();
  const [completed, setCompleted] = useState<ReadonlyMap<string, string | null>>(() =>
    readDemoCompletions(workspaceId),
  );
  const [dispatched, setDispatched] = useState<ReadonlySet<string>>(() =>
    readDemoFleetDispatches(workspaceId),
  );
  const [simulationRevision, setSimulationRevision] = useState(0);

  const [failed, setFailed] = useState(false);
  const [attempt, setAttempt] = useState(0);
  const [expanded, setExpanded] = useState<{ id: string; list: DeliveryList }>();
  const [historyFilters, setHistoryFilters] = useState(() => readDemoHistoryFilters(workspaceId));
  const {
    search: historySearch,
    newestFirst,
    arrivalStart,
    arrivalEnd,
    panelExpanded,
    filtersBeforeReset,
    canRedoReset,
  } = historyFilters;
  const [pendingExport, setPendingExport] = useState<HistoryDocument>();
  const [failedExport, setFailedExport] = useState<HistoryDocument>();
  const historyExport = useRef<AbortController | null>(null);
  const historySearchInput = useRef<HTMLInputElement>(null);
  const historyArrivalStartInput = useRef<HTMLInputElement>(null);
  const historySortInput = useRef<HTMLSelectElement>(null);
  const focusHistoryResetAction = useRef(false);
  const deliveries = scenario?.map((delivery): DemoDelivery => ({
    ...delivery,
    status: simulatedDeliveryStatus(
      delivery.status,
      dispatched.has(delivery.id),
      completed.has(delivery.id),
    ),
  }));
  const selectedDelivery =
    expanded?.list === 'deliveries' ? deliveries?.find(({ id }) => id === expanded.id) : undefined;
  const history = deliveries
    ?.filter((delivery) => delivery.status === 'DELIVERED')
    .sort((first, second) => {
      const firstArrival = completed.get(first.id);
      const secondArrival = completed.get(second.id);
      if (!firstArrival) return secondArrival ? 1 : 0;
      if (!secondArrival) return -1;
      const difference = Date.parse(firstArrival) - Date.parse(secondArrival);
      return newestFirst ? -difference : difference;
    });
  const query = normalizeSearch(historySearch);
  const startDay = Number(arrivalStart.replaceAll('-', ''));
  const endDay = Number(arrivalEnd.replaceAll('-', ''));
  const shortcutDate = new Date();
  const activeShortcut = arrivalShortcuts.find((days) => {
    const period = getDemoArrivalPeriod(days, shortcutDate);
    return arrivalStart === period.arrivalStart && arrivalEnd === period.arrivalEnd;
  });
  const hasPeriod = Boolean(arrivalStart || arrivalEnd);
  const invalidPeriod = Boolean(arrivalStart && arrivalEnd && startDay > endDay);
  const periodLabel = activeShortcut ? text.arrivalShortcuts[activeShortcut] : text.customPeriod;
  const matchingHistory =
    history?.filter(({ id, reference, destination }) => {
      if (
        query &&
        !normalizeSearch(reference).includes(query) &&
        !normalizeSearch(destination).includes(query)
      )
        return false;
      if (!hasPeriod) return true;
      const arrivedAt = completed.get(id);
      if (!arrivedAt) return false;
      const day = localArrivalDay(arrivedAt);
      return (!arrivalStart || day >= startDay) && (!arrivalEnd || day <= endDay);
    }) ?? [];
  const hasHistoryResults = !invalidPeriod && matchingHistory.length > 0;
  function exportHistory() {
    if (!hasHistoryResults) return;
    const csv = serializeDemoHistoryCsv(text.historyExportHeaders, matchingHistory, completed);
    downloadHistory(new Blob([csv], { type: 'text/csv;charset=utf-8' }), text.historyCsvName);
  }

  async function exportHistoryDocument(format: HistoryDocument) {
    if (!hasHistoryResults || historyExport.current) return;
    const controller = new AbortController();
    historyExport.current = controller;
    setPendingExport(format);
    setFailedExport(undefined);
    try {
      if (format === 'pdf') {
        const { createDemoHistoryPdf } = await import('./demoHistoryPdf');
        if (controller.signal.aborted) return;
        const pdf = await createDemoHistoryPdf(
          text.history,
          text.historyExportHeaders,
          matchingHistory,
          completed,
        );
        if (!controller.signal.aborted) {
          downloadHistory(
            new Blob([new Uint8Array(pdf)], { type: 'application/pdf' }),
            text.historyPdfName,
          );
        }
      } else {
        const { createDemoHistoryExcel } = await import('./demoHistoryExcel');
        if (controller.signal.aborted) return;
        const workbook = await createDemoHistoryExcel(
          text.deliveredTotal,
          text.historyExportHeaders,
          matchingHistory,
          completed,
        );
        if (!controller.signal.aborted) downloadHistory(workbook, text.historyExcelName);
      }
    } catch {
      if (!controller.signal.aborted) setFailedExport(format);
    } finally {
      if (!controller.signal.aborted) {
        historyExport.current = null;
        setPendingExport(undefined);
      }
    }
  }

  useEffect(() => () => historyExport.current?.abort(), []);

  useEffect(() => {
    if (focusHistoryResetAction.current) {
      focusHistoryResetAction.current = false;
      document.getElementById('demo-delivery-history-reset-action')?.focus();
    }
  }, [filtersBeforeReset, canRedoReset]);

  function closeHistoryRoute() {
    setExpanded((previous) => (previous?.list === 'history' ? undefined : previous));
  }

  function saveHistoryFilters(changes: Partial<DemoHistoryFilters>) {
    const nextFilters = { ...historyFilters, ...changes };
    setHistoryFilters(nextFilters);
    writeDemoHistoryFilters(workspaceId, nextFilters);
  }

  function updateHistoryFilters(changes: Partial<DemoHistoryCriteria>) {
    saveHistoryFilters({ ...changes, filtersBeforeReset: undefined, canRedoReset: undefined });
  }

  function clearHistoryFilters(
    changes: Partial<DemoHistoryCriteria>,
    input = historySearchInput.current,
  ) {
    updateHistoryFilters(changes);
    closeHistoryRoute();
    focusHistoryFilter(input);
  }

  function restoreDefaultHistoryFilters() {
    focusHistoryResetAction.current = true;
    saveHistoryFilters({
      search: '',
      ...emptyArrivalPeriod,
      newestFirst: true,
      filtersBeforeReset: { search: historySearch, arrivalStart, arrivalEnd, newestFirst },
      canRedoReset: undefined,
    });
    closeHistoryRoute();
  }

  function undoHistoryReset(previousFilters: DemoHistoryCriteria) {
    focusHistoryResetAction.current = true;
    saveHistoryFilters({ ...previousFilters, filtersBeforeReset: undefined, canRedoReset: true });
    closeHistoryRoute();
  }

  function handleHistoryKeyDown(event: KeyboardEvent<HTMLElement>) {
    if (
      !event.ctrlKey ||
      event.altKey ||
      event.metaKey ||
      event.shiftKey ||
      event.defaultPrevented ||
      event.nativeEvent.isComposing ||
      event.repeat
    ) {
      return;
    }
    const target = event.target;
    if (
      target instanceof HTMLElement &&
      (target.isContentEditable || target.closest('input, textarea, select'))
    ) {
      return;
    }

    const key = event.key.toLowerCase();
    if (key === 'z' && filtersBeforeReset) {
      event.preventDefault();
      undoHistoryReset(filtersBeforeReset);
    } else if (key === 'y' && canRedoReset) {
      event.preventDefault();
      restoreDefaultHistoryFilters();
    }
  }

  function focusHistoryFilter(input: HTMLElement | null) {
    const focusTarget = panelExpanded
      ? input
      : document.getElementById('demo-delivery-history-filters-toggle');
    focusTarget?.focus();
  }
  function toggleRoute(id: string, list: DeliveryList) {
    if (
      list === 'deliveries' &&
      selectedDelivery?.id !== id &&
      window.matchMedia?.('(width < 64rem)').matches
    ) {
      document.getElementById('demo-operation-map')?.scrollIntoView?.({ block: 'start' });
    }
    setExpanded((previous) =>
      previous?.id === id && previous.list === list ? undefined : { id, list },
    );
  }
  const completeDelivery = useCallback(
    (deliveryId: string) => {
      const arrivedAt = new Date().toISOString();
      rememberDemoCompletion(workspaceId, deliveryId, arrivedAt);
      setCompleted((previous) =>
        previous.has(deliveryId) ? previous : new Map(previous).set(deliveryId, arrivedAt),
      );
    },
    [workspaceId],
  );

  useEffect(() => {
    const controller = new AbortController();
    const signal = AbortSignal.any([controller.signal, AbortSignal.timeout(10000)]);
    requestDemoDeliveries(workspaceId, signal)
      .then((items) => {
        if (controller.signal.aborted) return;
        if (items === null) onSessionLost();
        else setScenario(items);
      })
      .catch(() => {
        if (!controller.signal.aborted) setFailed(true);
      });
    return () => controller.abort();
  }, [attempt, onSessionLost, workspaceId]);

  function dispatchDelivery(id: string) {
    if (!deliveries?.some((item) => item.id === id && item.status === 'PLANNED')) return;
    rememberDemoFleetDispatch(workspaceId, id);
    setDispatched((previous) => new Set(previous).add(id));
  }

  function restartSimulation() {
    clearDemoCompletions();
    clearDemoFleetState(workspaceId);
    setCompleted(new Map());
    setDispatched(new Set());
    setExpanded(undefined);
    setSimulationRevision((previous) => previous + 1);
  }

  const renderedHistory = history && (
    <section
      aria-labelledby="demo-delivery-history-heading"
      className="mt-6 rounded-lg border border-wj-border bg-wj-panel px-4 sm:px-5"
      onKeyDown={handleHistoryKeyDown}
    >
      <div className="flex flex-wrap items-center justify-between gap-3 pt-4">
        <h3 id="demo-delivery-history-heading" className="text-lg font-semibold">
          {text.history}
        </h3>
        <div className="ml-auto flex flex-wrap items-center gap-2">
          <Button
            id="demo-delivery-history-filters-toggle"
            variant="ghost"
            aria-expanded={panelExpanded}
            aria-controls="demo-delivery-history-filters"
            onClick={() => saveHistoryFilters({ panelExpanded: !panelExpanded })}
          >
            {panelExpanded ? text.hideHistoryFilters : text.showHistoryFilters}
          </Button>
          <DemoHistoryExportMenu
            label={text.exportMenu}
            busyLabel={text.exportingHistory}
            disabled={!hasHistoryResults}
            busy={Boolean(pendingExport)}
            onExport={(format) => {
              if (format === 'csv') exportHistory();
              else void exportHistoryDocument(format);
            }}
          />
        </div>
      </div>
      {failedExport && (
        <p role="alert" className="mt-3 text-sm text-wj-silver">
          {failedExport === 'pdf' ? text.pdfExportFailed : text.excelExportFailed}
        </p>
      )}
      <div id="demo-delivery-history-filters" hidden={!panelExpanded}>
        <div className="mt-4 flex flex-col gap-3 sm:flex-row sm:items-end">
          <label className="block w-full max-w-md text-sm text-wj-silver">
            {text.historySearch}
            <input
              ref={historySearchInput}
              type="search"
              value={historySearch}
              onChange={(event) => {
                updateHistoryFilters({ search: event.currentTarget.value });
                closeHistoryRoute();
              }}
              className={historyInputClass}
            />
          </label>
          <label className="block w-full text-sm text-wj-silver sm:w-56 sm:shrink-0">
            {text.historySort}
            <select
              ref={historySortInput}
              value={newestFirst ? 'newest' : 'oldest'}
              onChange={(event) =>
                updateHistoryFilters({
                  newestFirst: event.currentTarget.value === 'newest',
                })
              }
              className={historyInputClass}
            >
              <option value="newest">{text.newestFirst}</option>
              <option value="oldest">{text.oldestFirst}</option>
            </select>
          </label>
        </div>
        <fieldset className="mt-4">
          <legend className="text-sm font-medium">{text.arrivalPeriod}</legend>
          <div className="mt-2 flex flex-wrap gap-2">
            {arrivalShortcuts.map((days) => {
              const active = days === activeShortcut;
              return (
                <Button
                  key={days}
                  variant={active ? 'primary' : 'secondary'}
                  aria-pressed={active}
                  onClick={() => {
                    updateHistoryFilters(getDemoArrivalPeriod(days));
                    closeHistoryRoute();
                  }}
                >
                  {text.arrivalShortcuts[days]}
                </Button>
              );
            })}
          </div>
          <div className="mt-2 flex flex-wrap items-end gap-3">
            <label className="block w-full max-w-44 text-sm text-wj-silver">
              {text.arrivalStart}
              <input
                ref={historyArrivalStartInput}
                type="date"
                value={arrivalStart}
                onChange={(event) => {
                  updateHistoryFilters({ arrivalStart: event.currentTarget.value });
                  closeHistoryRoute();
                }}
                aria-invalid={invalidPeriod}
                aria-describedby={invalidPeriod ? 'demo-history-period-error' : undefined}
                className={historyInputClass}
              />
            </label>
            <label className="block w-full max-w-44 text-sm text-wj-silver">
              {text.arrivalEnd}
              <input
                type="date"
                value={arrivalEnd}
                onChange={(event) => {
                  updateHistoryFilters({ arrivalEnd: event.currentTarget.value });
                  closeHistoryRoute();
                }}
                aria-invalid={invalidPeriod}
                aria-describedby={invalidPeriod ? 'demo-history-period-error' : undefined}
                className={historyInputClass}
              />
            </label>
          </div>
        </fieldset>
      </div>
      <dl className="my-3 grid grid-cols-[auto_minmax(0,1fr)] items-baseline gap-x-3 gap-y-1 text-sm">
        <dt className="font-medium text-wj-text">{text.appliedSearch}</dt>
        <dd className="text-wj-silver [overflow-wrap:anywhere]">
          {query ? historySearch.trim() : text.noSearch}
        </dd>
        {!invalidPeriod && (
          <>
            <dt className="font-medium text-wj-text">{text.appliedPeriod}</dt>
            <dd className="text-wj-silver">
              {hasPeriod && `${periodLabel} · `}
              {describeArrivalPeriod(arrivalStart, arrivalEnd, language)}
            </dd>
          </>
        )}
        <dt className="font-medium text-wj-text">{text.appliedSort}</dt>
        <dd className="text-wj-silver">{newestFirst ? text.newestFirst : text.oldestFirst}</dd>
        <dt className="font-medium text-wj-text">{text.historyResults}</dt>
        <dd className="text-wj-silver">
          <span id={invalidPeriod ? 'demo-history-period-error' : undefined} role="status">
            {invalidPeriod ? text.invalidPeriod : text.historyCount(matchingHistory.length)}
          </span>
        </dd>
      </dl>
      <div className="flex flex-wrap justify-end gap-2 pb-2">
        <Button
          variant="ghost"
          disabled={!historySearch}
          onClick={() => clearHistoryFilters({ search: '' })}
        >
          {text.clearSearch}
        </Button>
        <Button
          variant="ghost"
          disabled={!hasPeriod}
          onClick={() => clearHistoryFilters(emptyArrivalPeriod, historyArrivalStartInput.current)}
        >
          {text.clearPeriod}
        </Button>
        <Button
          variant="ghost"
          disabled={!historySearch && !hasPeriod}
          onClick={() => clearHistoryFilters({ search: '', ...emptyArrivalPeriod })}
        >
          {text.clearFilters}
        </Button>
        <Button
          variant="ghost"
          disabled={newestFirst}
          onClick={() => {
            updateHistoryFilters({ newestFirst: true });
            focusHistoryFilter(historySortInput.current);
          }}
        >
          {text.restoreSort}
        </Button>
        <Button
          variant="ghost"
          disabled={!historySearch && !hasPeriod && newestFirst}
          onClick={restoreDefaultHistoryFilters}
        >
          {text.restoreDefaults}
        </Button>
        {(filtersBeforeReset || canRedoReset) && (
          <Button
            id="demo-delivery-history-reset-action"
            variant="ghost"
            aria-keyshortcuts={filtersBeforeReset ? 'Control+Z' : 'Control+Y'}
            onClick={
              filtersBeforeReset
                ? () => undoHistoryReset(filtersBeforeReset)
                : restoreDefaultHistoryFilters
            }
          >
            {filtersBeforeReset ? text.undoRestoreDefaults : text.redoRestoreDefaults}
            <kbd aria-hidden="true" className="text-xs text-wj-muted">
              {filtersBeforeReset ? 'Ctrl+Z' : 'Ctrl+Y'}
            </kbd>
          </Button>
        )}
      </div>
      {hasHistoryResults && (
        <ul className="mt-1 divide-y divide-wj-border">
          {matchingHistory.map((delivery) => {
            const arrivedAt = completed.get(delivery.id) ?? null;
            const open = expanded?.id === delivery.id && expanded.list === 'history';
            const action = open ? text.closeRoute : text.openRoute;
            return (
              <li key={delivery.id}>
                <div className="flex flex-wrap items-center justify-between gap-x-5 gap-y-3 py-4">
                  <div>
                    <p className="text-xs text-wj-muted">{delivery.reference}</p>
                    <p className="mt-1 text-sm font-medium">
                      {delivery.origin} → {delivery.destination}
                    </p>
                  </div>
                  <div className="flex flex-wrap items-center gap-3">
                    <DemoArrivalTime arrivedAt={arrivedAt} language={language} />
                    <Button
                      variant="secondary"
                      aria-label={`${action} · ${delivery.reference}`}
                      aria-expanded={open}
                      aria-controls={open ? `delivery-route-${delivery.id}` : undefined}
                      onClick={() => toggleRoute(delivery.id, 'history')}
                    >
                      {action}
                    </Button>
                  </div>
                </div>
                {open && (
                  <DemoDeliveryRoute
                    deliveryId={delivery.id}
                    deliveryStatus={delivery.status}
                    workspaceId={workspaceId}
                    language={language}
                    arrivedAt={arrivedAt}
                    onSessionLost={onSessionLost}
                    onArrival={completeDelivery}
                  />
                )}
              </li>
            );
          })}
        </ul>
      )}
    </section>
  );
  return (
    <FleetSimulationProvider
      key={workspaceId + ':' + simulationRevision}
      workspaceId={workspaceId}
      deliveries={deliveries ?? []}
      onArrival={completeDelivery}
      onSessionLost={onSessionLost}
      onDispatch={dispatchDelivery}
      onRestart={restartSimulation}
      onSelect={(id) => setExpanded({ id, list: 'deliveries' })}
      onOverview={() => setExpanded(undefined)}
    >
      <EnterpriseWorkspace
        workspaceId={workspaceId}
        language={language}
        completed={completed}
        failed={failed}
        onRetry={() => {
          setFailed(false);
          setAttempt((previous) => previous + 1);
        }}
        historyContent={renderedHistory}
      >
        {
          <section aria-labelledby="demo-overview-heading" className="mt-5">
            <h2 id="demo-overview-heading" className="text-xl font-semibold">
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
            {!deliveries && (
              <div className="mt-3">
                {!failed && <p className="mb-2 text-sm text-wj-muted">{text.loading}</p>}
                <DemoSpainMap language={language} />
              </div>
            )}
            {deliveries && (
              <>
                <dl className="mt-3 flex flex-wrap gap-x-6 gap-y-2 text-sm">
                  {[
                    [text.deliveries, deliveries.length],
                    ...Object.entries(summaryStatus).map(([status, name]) => [
                      name,
                      deliveries.filter((delivery) => delivery.status === status).length,
                    ]),
                  ].map(([label, value]) => (
                    <div key={label} className="flex items-baseline gap-2">
                      <dt className="text-wj-muted">{label}</dt>
                      <dd className="font-semibold tabular-nums">{value}</dd>
                    </div>
                  ))}
                </dl>
                <section
                  aria-labelledby="demo-deliveries-heading"
                  className="mt-4 grid items-start gap-4 lg:grid-cols-[minmax(0,1fr)_19rem]"
                >
                  <div id="demo-operation-map" className="min-w-0 scroll-mt-20">
                    <h3 className="mb-2 text-base font-semibold">{text.map}</h3>
                    {selectedDelivery ? (
                      <DemoDeliveryRoute
                        key={selectedDelivery.id}
                        deliveryId={selectedDelivery.id}
                        deliveryStatus={selectedDelivery.status}
                        workspaceId={workspaceId}
                        language={language}
                        arrivedAt={completed.get(selectedDelivery.id) ?? null}
                        onSessionLost={onSessionLost}
                        onArrival={completeDelivery}
                        prominent
                      />
                    ) : (
                      <DemoFleetMap
                        language={language}
                        fallback={
                          <DemoHubMap
                            deliveries={deliveries ?? []}
                            language={language}
                            fallback={<DemoSpainMap language={language} />}
                          />
                        }
                      />
                    )}
                  </div>
                  <div className="min-w-0 rounded-lg border border-wj-border bg-wj-panel px-3">
                    <h3 id="demo-deliveries-heading" className="pt-3 text-base font-semibold">
                      {text.deliveries}
                    </h3>
                    <p className="mt-1 text-sm text-wj-muted">{text.mapHint}</p>
                    <ul className="mt-2 divide-y divide-wj-border">
                      {deliveries.map((delivery) => {
                        const open = expanded?.id === delivery.id && expanded.list === 'deliveries';
                        return (
                          <li key={delivery.id}>
                            <button
                              type="button"
                              aria-expanded={open}
                              aria-controls={open ? `delivery-route-${delivery.id}` : undefined}
                              className={`flex w-full cursor-pointer flex-wrap items-center justify-between gap-2 rounded-md px-2 py-3 text-left hover:bg-wj-surface ${open ? 'bg-wj-surface ring-1 ring-wj-border-strong ring-inset' : ''}`}
                              onClick={() => toggleRoute(delivery.id, 'deliveries')}
                            >
                              <span>
                                <span className="block text-xs text-wj-muted">
                                  {delivery.reference}
                                </span>
                                <span className="mt-1 block text-sm font-medium">
                                  {delivery.origin} → {delivery.destination}
                                </span>
                              </span>
                              <span className="flex flex-wrap items-center gap-2">
                                <span
                                  className={`rounded-full border px-3 py-1 text-xs ${statusTheme[delivery.status]}`}
                                >
                                  {text.status[delivery.status]}
                                </span>
                                <span className="text-sm font-medium text-wj-silver">
                                  {open ? text.closeRoute : text.openRoute}
                                </span>
                              </span>
                            </button>
                            <FleetDeliveryTelemetry deliveryId={delivery.id} language={language} />
                          </li>
                        );
                      })}
                    </ul>
                  </div>
                </section>
              </>
            )}
            {renderedHistory}
          </section>
        }
      </EnterpriseWorkspace>
    </FleetSimulationProvider>
  );
}

function DemoArrivalTime({
  arrivedAt,
  language,
}: {
  arrivedAt: string | null;
  language: Language;
}) {
  const text = copy[language];
  if (!arrivedAt) return <p className="text-sm text-wj-muted">{text.arrivalUnrecorded}</p>;

  const formatArrival = new Intl.DateTimeFormat(language === 'pt' ? 'pt-BR' : language, {
    dateStyle: 'short',
    timeStyle: 'medium',
  });
  return (
    <div>
      <p className="text-xs text-wj-muted">{text.arrivedAt}</p>
      <time className="mt-1 block text-sm tabular-nums" dateTime={arrivedAt}>
        {formatArrival.format(new Date(arrivedAt))}
      </time>
    </div>
  );
}

function DemoDeliveryRoute({
  deliveryId,
  deliveryStatus,
  workspaceId,
  language,
  arrivedAt,
  onSessionLost,
  onArrival,
  prominent = false,
}: {
  deliveryId: string;
  deliveryStatus: DeliveryStatus;
  workspaceId: string;
  language: Language;
  arrivedAt: string | null;
  onSessionLost: () => void;
  onArrival: (deliveryId: string) => void;
  prominent?: boolean;
}) {
  const text = copy[language];
  const delivered = deliveryStatus === 'DELIVERED';
  const [detail, setDetail] = useState<DemoDeliveryDetail>();
  const [failed, setFailed] = useState(false);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    const signal = AbortSignal.any([controller.signal, AbortSignal.timeout(10000)]);
    requestDemoDelivery(workspaceId, deliveryId, signal)
      .then((result) => {
        if (controller.signal.aborted) return;
        if (result === null) onSessionLost();
        else setDetail(result);
      })
      .catch(() => {
        if (!controller.signal.aborted) setFailed(true);
      });
    return () => controller.abort();
  }, [attempt, deliveryId, onSessionLost, workspaceId]);

  const heading = `delivery-heading-${deliveryId}`;
  return (
    <section
      id={`delivery-route-${deliveryId}`}
      aria-labelledby={heading}
      className={prominent ? '' : 'mb-4 rounded-lg border border-wj-border bg-wj-background p-4'}
    >
      <h4 id={heading} className={prominent ? 'sr-only' : 'font-semibold'}>
        {text.route}
      </h4>
      {!detail && !failed && <p className="mt-2 text-sm text-wj-muted">{text.routeLoading}</p>}
      {failed && (
        <div className="mt-2">
          <p role="alert">{text.routeError}</p>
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
      {!detail && prominent && <DemoSpainMap language={language} />}
      {detail && (
        <div
          className={
            prominent
              ? 'grid gap-3'
              : 'mt-3 grid gap-4 lg:grid-cols-[minmax(0,2.4fr)_minmax(0,1fr)]'
          }
        >
          <DemoFleetMap
            language={language}
            selectedId={deliveryId}
            fallback={
              <DemoDeliveryMap
                detail={detail}
                language={language}
                alreadyDelivered={delivered}
                onArrival={onArrival}
                prominent={prominent}
              />
            }
          />
          <div>
            <p role="status" className="text-sm text-wj-silver">
              {text.statusLabel} · {text.status[deliveryStatus]}
            </p>
            {delivered && (
              <div className="mt-3">
                <DemoArrivalTime arrivedAt={arrivedAt} language={language} />
              </div>
            )}
            <ol className="mt-3 list-inside list-decimal space-y-2 text-sm">
              {detail.stops.map((city, index) => (
                <li key={`${index}-${city}`}>{city}</li>
              ))}
            </ol>
          </div>
        </div>
      )}
    </section>
  );
}
