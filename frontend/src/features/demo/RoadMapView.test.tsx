import { act, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import RoadMap from './RoadMapView';
import { madridRoads, roadPosition } from './roadGeometry';
import type { FleetVehicle } from './fleetSimulationContext';

const mocks = vi.hoisted(() => {
  function layer() {
    const events = new Map<string, () => void>();
    const element = document.createElement('div');
    const obj = {
      events,
      element,
      addTo: vi.fn(),
      bindTooltip: vi.fn(),
      on: vi.fn((event: string, fn: () => void) => events.set(event, fn)),
      remove: vi.fn(),
      setIcon: vi.fn(),
      setStyle: vi.fn(),
      setLatLng: vi.fn(),
      getElement: vi.fn(() => element),
    };
    obj.addTo.mockReturnValue(obj);
    obj.bindTooltip.mockReturnValue(obj);
    return obj;
  }
  const mapEvents = new Map<string, () => void>();
  const mapInstance = {
    setView: vi.fn(),
    on: vi.fn((event: string, fn: () => void) => mapEvents.set(event, fn)),
    stop: vi.fn(),
    invalidateSize: vi.fn(),
    fitBounds: vi.fn(),
    getCenter: vi.fn(() => ({ lat: 40.3, lng: -3.6 })),
    getZoom: vi.fn(() => 6),
    getContainer: vi.fn<() => HTMLElement>(),
    remove: vi.fn(),
  };
  const map = vi.fn((element: HTMLElement) => {
    mapInstance.getContainer.mockReturnValue(element);
    return mapInstance;
  });
  const bounds = { extend: vi.fn() };
  return {
    map,
    mapInstance,
    mapEvents,
    bounds,
    latLngBounds: vi.fn(() => bounds),
    marker: vi.fn(layer),
    circleMarker: vi.fn(layer),
    polyline: vi.fn(layer),
    tileLayer: vi.fn(layer),
    divIcon: vi.fn((args: unknown) => args),
    scale: vi.fn(() => ({ addTo: vi.fn() })),
  };
});
vi.mock('leaflet', () => ({
  map: mocks.map,
  latLngBounds: mocks.latLngBounds,
  marker: mocks.marker,
  circleMarker: mocks.circleMarker,
  polyline: mocks.polyline,
  tileLayer: mocks.tileLayer,
  divIcon: mocks.divIcon,
  control: { scale: mocks.scale },
}));
vi.mock('leaflet/dist/leaflet.css', () => ({}));

const road = madridRoads.get('Valencia')!;
const initial: FleetVehicle = {
  id: 'route',
  reference: 'WJ-TEST',
  origin: 'Madrid',
  destination: 'Valencia',
  status: 'PLANNED',
  progress: 0,
  road,
};
const resize = { observe: vi.fn(), disconnect: vi.fn() };
let notifyResize: ResizeObserverCallback | undefined;
beforeEach(() => {
  vi.clearAllMocks();
  vi.spyOn(HTMLElement.prototype, 'clientWidth', 'get').mockReturnValue(900);
  vi.stubGlobal(
    'ResizeObserver',
    class {
      constructor(callback: ResizeObserverCallback) {
        notifyResize = callback;
      }
      observe = resize.observe;
      disconnect = resize.disconnect;
    },
  );
});
afterEach(() => vi.unstubAllGlobals());

describe('real-road map integration', () => {
  it('keeps the framing during movement, enables scroll zoom, updates markers and selects routes', () => {
    const select = vi.fn(),
      inspect = vi.fn();
    const { rerender, unmount } = render(
      <RoadMap
        vehicles={[initial]}
        selected={false}
        language="en"
        onSelect={select}
        onInspect={inspect}
      />,
    );
    expect(mocks.map).toHaveBeenCalledWith(
      expect.any(HTMLElement),
      expect.objectContaining({ scrollWheelZoom: true, maxZoom: 19 }),
    );
    expect(mocks.bounds.extend).toHaveBeenCalledWith([36, -9.4]);
    expect(mocks.mapInstance.fitBounds).toHaveBeenCalledTimes(1);
    const marker = mocks.marker.mock.results[0]!.value;
    const line = mocks.polyline.mock.results[0]!.value;
    const endpoint = mocks.circleMarker.mock.results[1]!.value;
    expect(marker.getElement().getAttribute('aria-label')).toContain('Madrid');
    marker.events.get('click')?.();
    line.events.get('click')?.();
    endpoint.events.get('click')?.();
    marker.events.get('mouseover')?.();
    expect(select).toHaveBeenCalledTimes(3);
    expect(inspect).toHaveBeenCalledWith('route');
    const active: FleetVehicle = { ...initial, status: 'IN_TRANSIT', progress: 0.37 };
    rerender(
      <RoadMap
        vehicles={[active]}
        selected={false}
        language="en"
        onSelect={select}
        onInspect={inspect}
      />,
    );
    expect(marker.setIcon).toHaveBeenCalledTimes(1);
    expect(marker.setLatLng).toHaveBeenLastCalledWith(roadPosition(road, 0.37));
    expect(marker.element.title).toContain('37%');
    expect(line.setStyle).toHaveBeenCalledWith(expect.objectContaining({ color: '#137ee9' }));
    expect(endpoint.setStyle).toHaveBeenCalledWith({ fillColor: '#137ee9' });
    expect(mocks.mapInstance.fitBounds).toHaveBeenCalledTimes(1);
    rerender(<RoadMap vehicles={[active]} selected language="en" onSelect={select} />);
    expect(mocks.mapInstance.fitBounds).toHaveBeenLastCalledWith(
      mocks.bounds,
      expect.objectContaining({ maxZoom: 10 }),
    );
    fireEvent.click(screen.getByRole('button', { name: 'Fit routes' }));
    expect(mocks.mapInstance.fitBounds).toHaveBeenCalledTimes(3);
    mocks.mapEvents.get('zoomend')?.();
    expect(mocks.mapInstance.getContainer().dataset.zoom).toBe('6');
    notifyResize?.([], resize as unknown as ResizeObserver);
    expect(mocks.mapInstance.invalidateSize).toHaveBeenCalledWith(
      expect.objectContaining({ debounceMoveend: true }),
    );
    act(() => mocks.tileLayer.mock.results[0]!.value.events.get('tileerror')?.());
    expect(screen.getByRole('status')).toHaveTextContent('Some map tiles are unavailable');
    rerender(<RoadMap vehicles={[]} selected={false} language="en" onSelect={select} />);
    expect(marker.remove).toHaveBeenCalledOnce();
    expect(line.remove).toHaveBeenCalledOnce();
    expect(endpoint.remove).toHaveBeenCalledOnce();
    fireEvent.click(screen.getByRole('button', { name: 'Fit routes' }));
    expect(mocks.mapInstance.fitBounds).toHaveBeenCalledTimes(3);
    unmount();
    expect(resize.disconnect).toHaveBeenCalledOnce();
    expect(mocks.mapInstance.remove).toHaveBeenCalledOnce();
  });
});
