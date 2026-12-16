import { useContext } from 'react';
import type { ReactNode } from 'react';
import type { Language } from '../institutional/content';
import { ControlTowerContext } from './controlTowerContext';
import { spainProjection } from './deliveryMapMath';
import type { DemoDelivery } from './demoWorkspace';
import boundaries from './spainBoundaries.json';

const coordinates: Record<string, readonly [number, number]> = {
  Madrid: [-3.70256, 40.4165],
  Valencia: [-0.37966, 39.47391],
  Zaragoza: [-0.87734, 41.65606],
  Córdoba: [-4.77275, 37.89155],
  Pamplona: [-1.64323, 42.81687],
  Burgos: [-3.70184, 42.34106],
  Granada: [-3.60667, 37.18817],
};

const labels = {
  en: {
    title: 'Madrid delivery network',
    planned: 'Planned',
    transit: 'In transit',
    delivered: 'Delivered',
    note: 'Schematic routes · Natural Earth',
  },
  pt: {
    title: 'Rede de entregas de Madrid',
    planned: 'Planejadas',
    transit: 'Em trânsito',
    delivered: 'Concluídas',
    note: 'Trajetos ilustrativos · Natural Earth',
  },
  es: {
    title: 'Red de entregas de Madrid',
    planned: 'Planificadas',
    transit: 'En tránsito',
    delivered: 'Entregadas',
    note: 'Rutas esquemáticas · Natural Earth',
  },
};

const colors = {
  PLANNED: '#8b9db6',
  IN_TRANSIT: '#50b7ff',
  DELIVERED: '#48d9a0',
};

export function DemoHubMap({
  deliveries,
  language,
  fallback,
}: {
  deliveries: readonly DemoDelivery[];
  language: Language;
  fallback: ReactNode;
}) {
  const enabled = useContext(ControlTowerContext);
  const routes = deliveries.filter(
    (delivery) =>
      Object.hasOwn(coordinates, delivery.origin) &&
      Object.hasOwn(coordinates, delivery.destination),
  );

  if (!enabled || routes.length === 0) return <>{fallback}</>;

  const width = 900;
  const height = 540;
  const project = spainProjection(width, height);
  const text = labels[language];
  const madrid = project(-3.70256, 40.4165);

  return (
    <figure className="wj-ct-network">
      <svg viewBox={`0 0 ${width} ${height}`} role="img" aria-label={text.title}>
        <rect width={width} height={height} fill="#0c1929" />
        {(['PRT', 'FRA', 'MAR', 'ESP'] as const).flatMap((country) =>
          boundaries[country].map((ring, index) => {
            const points = ring.flatMap(([longitude, latitude]) => {
              if (longitude === undefined || latitude === undefined) return [];
              const { x, y } = project(longitude, latitude);
              return [`${x},${y}`];
            });
            return (
              <polygon
                key={`${country}-${index}`}
                points={points.join(' ')}
                fill={country === 'ESP' ? '#20384e' : '#14263a'}
                stroke="#345069"
                strokeWidth={0.9}
              />
            );
          }),
        )}
        {routes.map(({ id, origin, destination, status }) => {
          const startCoordinates = coordinates[origin];
          const endCoordinates = coordinates[destination];
          if (!startCoordinates || !endCoordinates) return null;
          const start = project(...startCoordinates);
          const end = project(...endCoordinates);
          const color = colors[status];
          return (
            <g key={id} data-delivery-status={status}>
              <line
                x1={start.x}
                y1={start.y}
                x2={end.x}
                y2={end.y}
                stroke="#0c1929"
                strokeWidth={7}
              />
              <line
                x1={start.x}
                y1={start.y}
                x2={end.x}
                y2={end.y}
                stroke={color}
                strokeWidth={3}
                strokeLinecap="round"
                strokeDasharray={status === 'PLANNED' ? '7 6' : undefined}
              />
              <circle cx={end.x} cy={end.y} r={6} stroke="#0c1929" strokeWidth={2} fill={color} />
              <text x={end.x + 10} y={end.y + 4} fill="#ecf5ff" fontSize={12} fontWeight={600}>
                {destination}
              </text>
            </g>
          );
        })}
        <circle cx={madrid.x} cy={madrid.y} r={15} fill="#4f9fff" opacity={0.2} />
        <circle cx={madrid.x} cy={madrid.y} r={7} stroke="#dceeff" strokeWidth={2} fill="#4f9fff" />
        <text x={madrid.x + 16} y={madrid.y - 10} fill="#fff" fontSize={14} fontWeight={700}>
          Madrid
        </text>
      </svg>
      <figcaption>
        <div className="wj-ct-legend">
          <span>
            <i data-status="PLANNED" />
            {text.planned}
          </span>
          <span>
            <i data-status="IN_TRANSIT" />
            {text.transit}
          </span>
          <span>
            <i data-status="DELIVERED" />
            {text.delivered}
          </span>
        </div>
        <small>{text.note}</small>
      </figcaption>
    </figure>
  );
}
