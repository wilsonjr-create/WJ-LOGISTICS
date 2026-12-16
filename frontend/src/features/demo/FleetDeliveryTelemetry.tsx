import { useContext } from 'react';
import type { Language } from '../institutional/content';
import { FleetSimulationContext } from './fleetSimulationContext';
import { fleetCopy } from './fleetCopy';

export function FleetDeliveryTelemetry({
  deliveryId,
  language,
}: {
  deliveryId: string;
  language: Language;
}) {
  const fleet = useContext(FleetSimulationContext);
  const vehicle = fleet?.vehicles.find(({ id }) => id === deliveryId);
  if (!fleet?.ready || !vehicle) return null;
  const text = fleetCopy[language];
  const remaining = Math.ceil(vehicle.road.distanceKm * (1 - vehicle.progress));
  const percent = Math.floor(vehicle.progress * 100);
  return (
    <div className="wj-fleet-row-telemetry" data-status={vehicle.status}>
      <div className="wj-fleet-row-metrics">
        <span>
          {text.progress} <strong>{percent}%</strong>
        </span>
        <span>{remaining} km</span>
      </div>
      <progress
        max={1}
        value={vehicle.progress}
        aria-label={vehicle.reference + ' · ' + text.progress}
      />
      {vehicle.status === 'PLANNED' ? (
        <button
          type="button"
          className="wj-fleet-dispatch"
          onClick={() => fleet.dispatch(deliveryId)}
        >
          {text.dispatch}
        </button>
      ) : (
        <div className="wj-fleet-row-metrics">
          <span>
            {vehicle.status === 'DELIVERED'
              ? text.status.DELIVERED
              : fleet.paused
                ? text.paused
                : '80 km/h'}
          </span>
          <span>
            {vehicle.status === 'IN_TRANSIT' ? Math.ceil((remaining * 60) / 80) + ' min' : '100%'}
          </span>
        </div>
      )}
    </div>
  );
}
