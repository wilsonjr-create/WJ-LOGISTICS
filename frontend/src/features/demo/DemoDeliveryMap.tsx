import { useEffect, useMemo, useRef, useState } from 'react';
import type { Language } from '../institutional/content';
import { Button } from '../../shared/components/Button';
import {
  advanceRouteProgress,
  positionAlongRoute,
  routeDistances,
  routeTelemetry,
  spainProjection,
} from './deliveryMapMath';
import type { DemoDeliveryDetail } from './demoWorkspace';
import boundaries from './spainBoundaries.json';

const colors = {
  water: '#0a1b29',
  land: '#1e3647',
  neighbor: '#152936',
  boundary: '#51697a',
  route: '#74c8ff',
  vehicle: '#ffca76',
};

const mapHeight = 'relative h-[clamp(17rem,42vw,28rem)]';
const mapLanguages = {
  en: 'Map of Spain',
  pt: 'Mapa da Espanha',
  es: 'Mapa de España',
};
const mapCities = [
  { name: 'Bilbao', longitude: -2.93, latitude: 43.26 },
  { name: 'Barcelona', longitude: 2.17, latitude: 41.39 },
  { name: 'Madrid', longitude: -3.7, latitude: 40.42 },
  { name: 'Valencia', longitude: -0.38, latitude: 39.47 },
  { name: 'Sevilla', longitude: -5.98, latitude: 37.39 },
];

const labels = {
  en: {
    title: 'Map of mainland Spain',
    route: 'Simulated route',
    vehicle: 'Simulated vehicle position',
    remainingDistance: 'Remaining distance',
    estimatedArrival: 'Simulated arrival estimate',
    arrivalIn: 'In',
    awaitingDeparture: 'Awaiting departure',
    arrived: 'At destination',
    pause: 'Pause simulation',
    play: 'Play simulation',
    finished: 'Simulation complete',
    spain: 'SPAIN',
    france: 'FRANCE',
  },
  pt: {
    title: 'Mapa da Espanha peninsular',
    route: 'Trajeto simulado',
    vehicle: 'Posição simulada do veículo',
    remainingDistance: 'Distância restante',
    estimatedArrival: 'Previsão de chegada simulada',
    arrivalIn: 'Em',
    awaitingDeparture: 'Aguardando partida',
    arrived: 'No destino',
    pause: 'Pausar simulação',
    play: 'Continuar simulação',
    finished: 'Simulação concluída',
    spain: 'ESPANHA',
    france: 'FRANÇA',
  },
  es: {
    title: 'Mapa de la España peninsular',
    route: 'Trayecto simulado',
    vehicle: 'Posición simulada del vehículo',
    remainingDistance: 'Distancia restante',
    estimatedArrival: 'Llegada estimada (simulada)',
    arrivalIn: 'En',
    awaitingDeparture: 'Pendiente de salida',
    arrived: 'En destino',
    pause: 'Pausar simulación',
    play: 'Continuar simulación',
    finished: 'Simulación completada',
    spain: 'ESPAÑA',
    france: 'FRANCIA',
  },
};

function drawBasemap(
  context: CanvasRenderingContext2D,
  width: number,
  height: number,
  project: ReturnType<typeof spainProjection>,
  copy: (typeof labels)[Language],
) {
  context.fillStyle = colors.water;
  context.fillRect(0, 0, width, height);
  context.lineJoin = 'round';

  for (const country of ['PRT', 'FRA', 'MAR', 'ESP'] as const) {
    for (const ring of boundaries[country]) {
      context.beginPath();
      ring.forEach(([longitude, latitude], index) => {
        if (longitude === undefined || latitude === undefined) return;
        const { x, y } = project(longitude, latitude);
        if (index === 0) context.moveTo(x, y);
        else context.lineTo(x, y);
      });
      context.closePath();
      context.fillStyle = country === 'ESP' ? colors.land : colors.neighbor;
      context.fill();
      context.strokeStyle = colors.boundary;
      context.lineWidth = 0.8;
      context.stroke();
    }
  }

  context.font = `600 ${width < 350 ? 9 : 11}px sans-serif`;
  context.textAlign = 'center';
  context.fillStyle = '#91a7b8';
  const names = [
    { name: copy.spain, longitude: -3.2, latitude: 38.7 },
    { name: 'PORTUGAL', longitude: -8, latitude: 40.2 },
    { name: copy.france, longitude: 1.4, latitude: 44.15 },
  ];
  for (const { name, longitude, latitude } of names) {
    const { x, y } = project(longitude, latitude);
    context.fillText(name, x, y);
  }
}

function drawMap(
  context: CanvasRenderingContext2D,
  width: number,
  height: number,
  path: DemoDeliveryDetail['path'],
  progress: number,
  distances: ReturnType<typeof routeDistances>,
  copy: (typeof labels)[Language],
) {
  const project = spainProjection(width, height, path);
  drawBasemap(context, width, height, project, copy);
  const points = path.map(({ longitude, latitude }) => project(longitude, latitude));
  context.beginPath();
  points.forEach(({ x, y }, index) => {
    if (index === 0) context.moveTo(x, y);
    else context.lineTo(x, y);
  });
  context.lineCap = 'round';
  context.strokeStyle = colors.water;
  context.lineWidth = 6;
  context.stroke();
  context.strokeStyle = colors.route;
  context.lineWidth = 3;
  context.stroke();

  context.fillStyle = '#edf6ff';
  for (const { x, y } of points) {
    context.beginPath();
    context.arc(x, y, 3.3, 0, Math.PI * 2);
    context.fill();
  }

  const vehicle = positionAlongRoute(points, progress, distances);
  if (vehicle) {
    context.beginPath();
    context.arc(vehicle.x, vehicle.y, 8, 0, Math.PI * 2);
    context.fillStyle = 'rgba(255, 202, 118, 0.24)';
    context.fill();
    context.beginPath();
    context.arc(vehicle.x, vehicle.y, 4.6, 0, Math.PI * 2);
    context.fillStyle = colors.vehicle;
    context.fill();
  }
}

function canvasViewport(canvas: HTMLCanvasElement, context: CanvasRenderingContext2D) {
  const { clientWidth: width, clientHeight: height } = canvas;
  if (!width || !height) return undefined;
  const ratio = window.devicePixelRatio || 1;
  const pixelWidth = Math.round(width * ratio);
  const pixelHeight = Math.round(height * ratio);
  if (canvas.width !== pixelWidth) canvas.width = pixelWidth;
  if (canvas.height !== pixelHeight) canvas.height = pixelHeight;
  context.setTransform(ratio, 0, 0, ratio, 0, 0);
  return { width, height };
}

export function DemoSpainMap({ language }: { language: Language }) {
  const ref = useRef<HTMLCanvasElement>(null);
  useEffect(() => {
    const canvas = ref.current;
    if (!canvas?.clientWidth) return;
    const context = canvas.getContext('2d');
    if (!context) return;
    function paint() {
      if (!canvas || !context) return;
      const size = canvasViewport(canvas, context);
      if (!size) return;
      const { width, height } = size;
      const project = spainProjection(width, height);
      drawBasemap(context, width, height, project, labels[language]);
      context.font = '500 12px sans-serif';
      context.textAlign = 'left';
      context.fillStyle = '#dbe9f4';
      for (const { name, longitude, latitude } of mapCities) {
        const { x, y } = project(longitude, latitude);
        context.beginPath();
        context.arc(x, y, 2.5, 0, Math.PI * 2);
        context.fill();
        context.fillText(name, x + 7, y + 4);
      }
    }
    paint();
    const observer = new ResizeObserver(paint);
    observer.observe(canvas);
    return () => observer.disconnect();
  }, [language]);

  return (
    <div className={`${mapHeight} overflow-hidden rounded-lg border border-wj-border bg-[#0a1b29]`}>
      <canvas
        ref={ref}
        className="absolute inset-0 size-full"
        role="img"
        aria-label={mapLanguages[language]}
      />
      <span className="absolute right-2 bottom-2 rounded bg-[#0a1b29] px-2 py-1 text-xs text-wj-muted">
        Natural Earth
      </span>
    </div>
  );
}

function formatRemainingTime(locale: string, totalMinutes: number) {
  const hours = Math.floor(totalMinutes / 60);
  const minutes = totalMinutes % 60;
  const minutesText = new Intl.NumberFormat(locale, { style: 'unit', unit: 'minute' }).format(
    minutes,
  );
  if (hours === 0) return minutesText;
  const hoursText = new Intl.NumberFormat(locale, { style: 'unit', unit: 'hour' }).format(hours);
  return minutes === 0 ? hoursText : `${hoursText} ${minutesText}`;
}

export function DemoDeliveryMap({
  detail,
  language,
  alreadyDelivered,
  onArrival,
  prominent = false,
}: {
  detail: DemoDeliveryDetail;
  language: Language;
  alreadyDelivered: boolean;
  onArrival: (deliveryId: string) => void;
  prominent?: boolean;
}) {
  const ref = useRef<HTMLCanvasElement>(null);
  const elapsed = useRef(0);
  const copy = labels[language];
  const locale = language === 'pt' ? 'pt-BR' : language;
  const distances = useMemo(() => routeDistances(detail.path), [detail.path]);
  const [startingProgress] = useState(() => (alreadyDelivered ? 1 : detail.progress));
  const canAnimate = detail.delivery.status === 'IN_TRANSIT' && startingProgress < 1;
  const [playing, setPlaying] = useState(
    () => canAnimate && !window.matchMedia?.('(prefers-reduced-motion: reduce)').matches,
  );
  const [telemetry, setTelemetry] = useState(() =>
    routeTelemetry(distances.total, startingProgress),
  );
  const finished = telemetry.percent === 100;
  const progress = new Intl.NumberFormat(locale, {
    style: 'percent',
  }).format(telemetry.percent / 100);
  const distance = new Intl.NumberFormat(locale, { style: 'unit', unit: 'kilometer' }).format(
    telemetry.remainingKm,
  );
  const arrival = finished
    ? copy.arrived
    : detail.delivery.status === 'PLANNED'
      ? copy.awaitingDeparture
      : `${copy.arrivalIn} ${formatRemainingTime(locale, telemetry.remainingMinutes)}`;

  useEffect(() => {
    const canvas = ref.current;
    const context = canvas?.getContext('2d');
    if (!canvas || !context) return;

    const currentProgress = () => advanceRouteProgress(startingProgress, elapsed.current);
    const paint = (position: number) => {
      const size = canvasViewport(canvas, context);
      if (size) drawMap(context, size.width, size.height, detail.path, position, distances, copy);
    };

    paint(currentProgress());
    const observer = new ResizeObserver(() => paint(currentProgress()));
    observer.observe(canvas);

    let frame = 0;
    if (canAnimate && playing && currentProgress() < 1) {
      const startedAt = performance.now() - elapsed.current;
      const advance = (now: number) => {
        elapsed.current = Math.max(elapsed.current, now - startedAt);
        const position = currentProgress();
        paint(position);
        const next = routeTelemetry(distances.total, position);
        setTelemetry((previous) =>
          previous.percent === next.percent &&
          previous.remainingKm === next.remainingKm &&
          previous.remainingMinutes === next.remainingMinutes
            ? previous
            : next,
        );
        if (position < 1) frame = requestAnimationFrame(advance);
        else onArrival(detail.delivery.id);
      };
      frame = requestAnimationFrame(advance);
    }
    return () => {
      cancelAnimationFrame(frame);
      observer.disconnect();
    };
  }, [canAnimate, copy, detail, distances, onArrival, playing, startingProgress]);

  return (
    <figure className="min-w-0 overflow-hidden rounded-lg border border-wj-border bg-[#0a1b29]">
      <div className={prominent ? mapHeight : 'relative aspect-[4/3]'}>
        <canvas
          ref={ref}
          className="absolute inset-0 size-full"
          role="img"
          aria-label={`${copy.title}. ${detail.stops.join(' → ')}. ${copy.vehicle} · ${progress}`}
        />
      </div>
      <figcaption className="border-t border-wj-border">
        <dl className="grid grid-cols-2 gap-3 px-3 py-3">
          <div>
            <dt className="text-xs text-wj-silver">{copy.remainingDistance}</dt>
            <dd className="mt-1 text-sm font-semibold tabular-nums">{distance}</dd>
          </div>
          <div>
            <dt className="text-xs text-wj-silver">{copy.estimatedArrival}</dt>
            <dd className="mt-1 text-sm font-semibold tabular-nums">{arrival}</dd>
          </div>
        </dl>
        <div className="flex flex-wrap items-center gap-x-5 gap-y-2 border-t border-wj-border px-3 py-2 text-xs text-wj-silver">
          <span className="inline-flex items-center gap-2">
            <span aria-hidden="true" className="h-0.5 w-4 bg-[#74c8ff]" />
            {copy.route}
          </span>
          <span className="inline-flex items-center gap-2">
            <span aria-hidden="true" className="size-2 rounded-full bg-[#ffca76]" />
            {copy.vehicle} · {progress}
          </span>
          {canAnimate && (
            <Button
              variant="secondary"
              disabled={finished}
              onClick={() => setPlaying((previous) => !previous)}
            >
              {finished ? copy.finished : playing ? copy.pause : copy.play}
            </Button>
          )}
          <span className="text-wj-muted">
            Natural Earth ·{' '}
            <a className="underline" href="https://www.geonames.org/">
              GeoNames
            </a>
          </span>
        </div>
      </figcaption>
    </figure>
  );
}
