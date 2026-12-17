import { useEffect, useRef, useState } from 'react';
import {
  circleMarker,
  control,
  divIcon,
  latLngBounds,
  map,
  marker,
  polyline,
  tileLayer,
} from 'leaflet';
import type { CircleMarker, Map as LeafletMap, Marker, Polyline } from 'leaflet';
import type { Language } from '../institutional/content';
import type { FleetVehicle } from './fleetSimulationContext';
import { roadPosition } from './roadGeometry';
import { routeLocation } from './enterpriseV8';
import { v8Copy } from './enterpriseV8Copy';
import 'leaflet/dist/leaflet.css';
import { fleetCopy } from './fleetCopy';

const colors = {
  PLANNED: '#64748b',
  IN_TRANSIT: '#137ee9',
  DELIVERED: '#059669',
};

const truckSvg =
  '<svg viewBox="0 0 24 24" width="21" height="21" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round"><path d="M2 5h13v12H2zM15 9h4l3 4v4h-7"/><circle cx="6" cy="18" r="2" fill="currentColor"/><circle cx="18" cy="18" r="2" fill="currentColor"/></svg>';

function truckIcon(status: FleetVehicle['status']) {
  return divIcon({
    className: `wj-road-marker wj-road-marker-${status.toLowerCase()}`,
    html: truckSvg,
    iconSize: [32, 32],
    iconAnchor: [16, 16],
  });
}

interface MapEntry {
  marker: Marker;
  line: Polyline;
  status: FleetVehicle['status'];
  tooltip: HTMLElement;
  endpoint: CircleMarker;
}

function fitRoads(instance: LeafletMap, vehicles: FleetVehicle[], selected: boolean) {
  if (!vehicles.length) return;
  const bounds = latLngBounds(vehicles.flatMap(({ road }) => road.positions));
  if (!selected) {
    // Mainland Spain and the actual scenario routes; no repeated auto-zoom during movement.
    bounds.extend([36.0, -9.4]);
    bounds.extend([43.85, 3.35]);
  }
  instance.stop();
  instance.invalidateSize({ pan: true, animate: false });
  instance.fitBounds(bounds, { padding: [18, 18], maxZoom: selected ? 10 : 7, animate: false });
  const center = instance.getCenter();
  instance.getContainer().dataset.zoom = String(instance.getZoom());
  instance.getContainer().dataset.center = JSON.stringify([center.lat, center.lng]);
}

export default function RoadMap({
  vehicles,
  language,
  selected,
  onSelect,
  onInspect,
}: {
  vehicles: FleetVehicle[];
  language: Language;
  selected: boolean;
  onSelect: (id: string) => void;
  onInspect?: (id: string) => void;
}) {
  const text = fleetCopy[language];
  const container = useRef<HTMLDivElement>(null);
  const mapRef = useRef<LeafletMap | null>(null);
  const entries = useRef(new Map<string, MapEntry>());
  const fitKey = useRef('');
  const [tileError, setTileError] = useState(false);
  const selection = useRef(onSelect);
  useEffect(() => {
    selection.current = onSelect;
  }, [onSelect]);
  const inspection = useRef(onInspect);
  useEffect(() => {
    inspection.current = onInspect;
  }, [onInspect]);

  useEffect(() => {
    if (!container.current) return;
    const instance = map(container.current, {
      zoomControl: true,
      scrollWheelZoom: true,
      wheelDebounceTime: 40,
      minZoom: 4.75,
      maxZoom: 19,
      zoomSnap: 0.25,
      zoomDelta: 0.75,
      wheelPxPerZoomLevel: 120,
    });
    instance.setView([40.3, -3.6], 6, { animate: false });
    control.scale({ imperial: false, position: 'bottomleft' }).addTo(instance);
    const hub = circleMarker([40.4165, -3.70256], {
      radius: 7,
      color: '#fff',
      weight: 2,
      fillColor: '#183c70',
      fillOpacity: 1,
      interactive: true,
    }).addTo(instance);
    hub.bindTooltip('Madrid · Hub', {
      permanent: false,
      direction: 'left',
      className: 'wj-road-hub-label',
      offset: [-7, 0],
    });
    mapRef.current = instance;
    instance.on('zoomend', () => {
      instance.getContainer().dataset.zoom = String(instance.getZoom());
    });
    const mapEntries = entries.current;

    const tiles = tileLayer(
      import.meta.env.VITE_DEMO_TILE_URL || 'https://tile.openstreetmap.org/{z}/{x}/{y}.png',
      {
        maxZoom: 19,
        attribution:
          '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap contributors</a> · <a href="https://www.openstreetmap.org/fixthemap">Fix map</a>',
      },
    ).addTo(instance);

    tiles.on('tileerror', () => setTileError(true));
    const resize = new ResizeObserver(() =>
      instance.invalidateSize({ pan: true, animate: false, debounceMoveend: true }),
    );
    resize.observe(container.current);

    return () => {
      resize.disconnect();
      instance.remove();
      mapEntries.clear();
      fitKey.current = '';
      mapRef.current = null;
    };
  }, []);

  useEffect(() => {
    const instance = mapRef.current;
    if (!instance) return;

    const visibleIds = new Set(vehicles.map(({ id }) => id));
    for (const [id, entry] of entries.current) {
      if (!visibleIds.has(id)) {
        entry.marker.remove();
        entry.line.remove();
        entry.endpoint.remove();
        entries.current.delete(id);
      }
    }

    for (const vehicle of vehicles) {
      const position = roadPosition(vehicle.road, vehicle.progress);
      const title = `${vehicle.reference} · ${vehicle.origin} → ${vehicle.destination}`;
      let entry = entries.current.get(vehicle.id);

      if (!entry) {
        const line = polyline(vehicle.road.positions, {
          color: colors[vehicle.status],
          weight: vehicle.status === 'IN_TRANSIT' ? 5 : 4,
          opacity: 0.9,
          dashArray: vehicle.status === 'PLANNED' ? '8 7' : '',
        }).addTo(instance);

        const tooltip = document.createElement('span');
        const truck = marker(position, {
          icon: truckIcon(vehicle.status),
          title,
          alt: title,
          keyboard: true,
        })
          .bindTooltip(tooltip, { direction: 'top', offset: [0, -16] })
          .addTo(instance);

        const endpoint = circleMarker(roadPosition(vehicle.road, 1), {
          radius: 5,
          color: '#ffffff',
          weight: 2,
          fillColor: colors[vehicle.status],
          fillOpacity: 1,
        }).addTo(instance);
        const endpointLabel = document.createElement('span');
        endpointLabel.textContent = vehicle.destination;
        endpoint.bindTooltip(endpointLabel, { direction: 'top' });
        endpoint.on('click', () => selection.current(vehicle.id));
        truck.on('click', () => selection.current(vehicle.id));
        truck.on('mouseover', () => inspection.current?.(vehicle.id));
        line.on('click', () => selection.current(vehicle.id));
        entry = { marker: truck, line, status: vehicle.status, tooltip, endpoint };
        entries.current.set(vehicle.id, entry);
      }

      if (entry.status !== vehicle.status) {
        entry.marker.setIcon(truckIcon(vehicle.status));
        entry.line.setStyle({
          color: colors[vehicle.status],
          weight: vehicle.status === 'IN_TRANSIT' ? 5 : 4,
          dashArray: vehicle.status === 'PLANNED' ? '8 7' : '',
        });
        entry.endpoint.setStyle({ fillColor: colors[vehicle.status] });
        entry.status = vehicle.status;
      }

      entry.marker.setLatLng(position);
      const { at, from, next } = routeLocation(vehicle);
      const label = at ?? [v8Copy[language].between, from, v8Copy[language].and, next].join(' ');
      entry.tooltip.textContent = [
        vehicle.reference,
        label,
        Math.floor(vehicle.progress * 100) + '%',
      ].join(' · ');
      const element = entry.marker.getElement();
      if (element) {
        element.title = entry.tooltip.textContent;
        element.setAttribute('aria-label', entry.tooltip.textContent);
      }
    }

    const key = vehicles.map(({ id }) => id).join(',') + ':' + selected;
    if (vehicles.length && fitKey.current !== key && instance.getContainer().clientWidth > 0) {
      fitRoads(instance, vehicles, selected);
      fitKey.current = key;
    }
  }, [vehicles, selected, language]);

  function fit() {
    if (mapRef.current) fitRoads(mapRef.current, vehicles, selected);
  }

  return (
    <div className="wj-road-map-wrap">
      <div ref={container} className="wj-road-map" />
      <button type="button" className="wj-road-fit" onClick={fit}>
        {text.fit}
      </button>
      {tileError && (
        <p className="wj-road-tile-error" role="status">
          {text.tiles}
        </p>
      )}
    </div>
  );
}
