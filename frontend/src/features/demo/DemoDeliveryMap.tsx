import { useEffect, useRef, useState } from 'react';
import type { Language } from '../institutional/content';
import { Button } from '../../shared/components/Button';
import { advanceRouteProgress, positionAlongRoute, spainProjection } from './deliveryMapMath';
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

const labels = {
  en: {
    title: 'Map of mainland Spain',
    route: 'Simulated route',
    vehicle: 'Simulated vehicle position',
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
    pause: 'Pausar simulación',
    play: 'Continuar simulación',
    finished: 'Simulación completada',
    spain: 'ESPAÑA',
    france: 'FRANCIA',
  },
};

function drawMap(
  context: CanvasRenderingContext2D,
  width: number,
  height: number,
  path: DemoDeliveryDetail['path'],
  progress: number,
  copy: (typeof labels)[Language],
) {
  const project = spainProjection(width, height, path);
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

  const vehicle = positionAlongRoute(points, progress);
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

export function DemoDeliveryMap({
  detail,
  language,
}: {
  detail: DemoDeliveryDetail;
  language: Language;
}) {
  const ref = useRef<HTMLCanvasElement>(null);
  const elapsed = useRef(0);
  const copy = labels[language];
  const canAnimate = detail.delivery.status === 'IN_TRANSIT' && detail.progress < 1;
  const [playing, setPlaying] = useState(
    () => canAnimate && !window.matchMedia?.('(prefers-reduced-motion: reduce)').matches,
  );
  const [percent, setPercent] = useState(() => Math.floor(detail.progress * 100));
  const finished = percent === 100;
  const progress = new Intl.NumberFormat(language === 'pt' ? 'pt-BR' : language, {
    style: 'percent',
  }).format(percent / 100);

  useEffect(() => {
    const canvas = ref.current;
    const context = canvas?.getContext('2d');
    if (!canvas || !context) return;

    const currentProgress = () => advanceRouteProgress(detail.progress, elapsed.current);
    const paint = (position: number) => {
      const { clientWidth: width, clientHeight: height } = canvas;
      if (!width || !height) return;
      const ratio = window.devicePixelRatio || 1;
      const pixelWidth = Math.round(width * ratio);
      const pixelHeight = Math.round(height * ratio);
      if (canvas.width !== pixelWidth) canvas.width = pixelWidth;
      if (canvas.height !== pixelHeight) canvas.height = pixelHeight;
      context.setTransform(ratio, 0, 0, ratio, 0, 0);
      drawMap(context, width, height, detail.path, position, copy);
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
        setPercent(Math.floor(position * 100));
        if (position < 1) frame = requestAnimationFrame(advance);
      };
      frame = requestAnimationFrame(advance);
    }
    return () => {
      cancelAnimationFrame(frame);
      observer.disconnect();
    };
  }, [canAnimate, copy, detail, playing]);

  return (
    <figure className="min-w-0 overflow-hidden rounded-lg border border-wj-border bg-[#0a1b29]">
      <div className="relative aspect-[4/3]">
        <canvas
          ref={ref}
          className="absolute inset-0 size-full"
          role="img"
          aria-label={`${copy.title}. ${detail.stops.join(' → ')}. ${copy.vehicle} · ${progress}`}
        />
      </div>
      <figcaption className="flex flex-wrap items-center gap-x-5 gap-y-2 border-t border-wj-border px-3 py-2 text-xs text-wj-silver">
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
      </figcaption>
    </figure>
  );
}
