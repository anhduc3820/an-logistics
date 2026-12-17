import { GeoJSONSource, Map as MapLibreMap, Marker, NavigationControl, Popup } from 'maplibre-gl';
import '../../lib/maplibreWorker';
import { useCallback, useEffect, useRef } from 'react';
import { buildMapStyle, ensurePmtilesProtocol } from '../masterdata/useMapLibre';
import type { FleetFeatureCollection } from './fleetGeoJson';
import { MAP_VI } from './vi';

const SOURCE_ID = 'fleet';
const VIETNAM_CENTER: [number, number] = [106.7, 10.8];

function syncPlateLabels(
  map: MapLibreMap,
  markers: Map<string, Marker>,
  data: FleetFeatureCollection,
  onSelect: (vehicleId: string, coords: [number, number]) => void,
) {
  const activeIds = new Set<string>();
  for (const feature of data.features) {
    const { vehicleId, plate } = feature.properties;
    const coords = feature.geometry.coordinates;
    activeIds.add(vehicleId);
    const existing = markers.get(vehicleId);
    if (existing) {
      existing.setLngLat(coords);
      existing.getElement().textContent = plate;
    } else {
      const el = document.createElement('button');
      el.type = 'button';
      el.className = 'fleet-plate-label';
      el.textContent = plate;
      el.addEventListener('click', (ev) => {
        ev.stopPropagation();
        onSelect(vehicleId, coords);
      });
      const marker = new Marker({ element: el, offset: [0, 18] }).setLngLat(coords).addTo(map);
      markers.set(vehicleId, marker);
    }
  }
  for (const [id, marker] of markers) {
    if (!activeIds.has(id)) {
      marker.remove();
      markers.delete(id);
    }
  }
}

/**
 * Một nguồn GeoJSON cho cả đội xe, cập nhật tại chỗ bằng `setData` và nhãn biển số HTML gọn nhẹ (không phụ thuộc glyph CDN,
 * tuân thủ ADR-09), để 30 xe đổi vị trí mỗi 30 giây mà bản đồ không giật.
 */
export function useFleetMap(data: FleetFeatureCollection, describe: (id: string) => string) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<MapLibreMap | null>(null);
  const popupRef = useRef<Popup | null>(null);
  const labelsRef = useRef<Map<string, Marker>>(new Map());
  const dataRef = useRef(data);
  const describeRef = useRef(describe);

  const openPopup = useCallback((vehicleId: string, coords: [number, number]) => {
    const map = mapRef.current;
    if (!map) {
      return;
    }
    popupRef.current?.remove();
    popupRef.current = new Popup()
      .setLngLat(coords)
      .setText(describeRef.current(vehicleId))
      .addTo(map);
  }, []);

  const focusVehicle = useCallback(
    (vehicleId: string) => {
      const map = mapRef.current;
      const feature = dataRef.current.features.find((f) => f.properties.vehicleId === vehicleId);
      if (!map || !feature) {
        return;
      }
      const coords = feature.geometry.coordinates;
      map.easeTo({ center: coords, zoom: Math.max(map.getZoom(), 13), duration: 350 });
      openPopup(vehicleId, coords);
    },
    [openPopup],
  );

  useEffect(() => {
    dataRef.current = data;
    describeRef.current = describe;
    const map = mapRef.current;
    const source = map?.getSource(SOURCE_ID);
    if (map && source instanceof GeoJSONSource) {
      void source.setData(data);
      syncPlateLabels(map, labelsRef.current, data, openPopup);
    }
  }, [data, describe, openPopup]);

  useEffect(() => {
    const container = containerRef.current;
    if (!container) {
      return;
    }
    const labels = labelsRef.current;
    ensurePmtilesProtocol();
    const map = new MapLibreMap({
      container,
      style: buildMapStyle(),
      center: VIETNAM_CENTER,
      zoom: 9,
      attributionControl: { customAttribution: MAP_VI.osmAttribution },
    });
    map.addControl(new NavigationControl({ showCompass: false }), 'top-right');
    map.on('load', () => {
      map.addSource(SOURCE_ID, { type: 'geojson', data: dataRef.current });
      map.addLayer({
        id: 'fleet-points',
        type: 'circle',
        source: SOURCE_ID,
        paint: {
          'circle-radius': 8,
          'circle-color': ['case', ['==', ['get', 'source'], 'DEVICE'], '#1677ff', '#fa8c16'],
          'circle-stroke-color': '#ffffff',
          'circle-stroke-width': 2,
        },
      });
      syncPlateLabels(map, labels, dataRef.current, openPopup);
      const fit = dataRef.current.features;
      if (fit.length > 0) {
        const first = fit[0]?.geometry.coordinates ?? VIETNAM_CENTER;
        map.jumpTo({ center: first, zoom: 11 });
      }
    });
    map.on('click', 'fleet-points', (ev) => {
      const id: unknown = ev.features?.[0]?.properties['vehicleId'];
      if (typeof id === 'string') {
        openPopup(id, [ev.lngLat.lng, ev.lngLat.lat]);
      }
    });
    mapRef.current = map;
    return () => {
      popupRef.current?.remove();
      popupRef.current = null;
      for (const marker of labels.values()) {
        marker.remove();
      }
      labels.clear();
      map.remove();
      mapRef.current = null;
    };
  }, [openPopup]);

  return { containerRef, focusVehicle };
}
