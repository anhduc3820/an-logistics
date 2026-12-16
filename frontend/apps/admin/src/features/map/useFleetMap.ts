import { GeoJSONSource, Map as MapLibreMap, Popup } from 'maplibre-gl';
import '../../lib/maplibreWorker';
import { useEffect, useRef } from 'react';
import { buildMapStyle, ensurePmtilesProtocol } from '../masterdata/useMapLibre';
import type { FleetFeatureCollection } from './fleetGeoJson';
import { MAP_VI } from './vi';

const SOURCE_ID = 'fleet';
const VIETNAM_CENTER: [number, number] = [106.7, 10.8];

/**
 * Một nguồn GeoJSON cho cả đội xe, cập nhật tại chỗ bằng `setData` (không tạo lại lớp hay điểm đánh dấu từng xe), để
 * 30 xe đổi vị trí mỗi 30 giây mà bản đồ không giật.
 */
export function useFleetMap(data: FleetFeatureCollection, describe: (id: string) => string) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<MapLibreMap | null>(null);
  const dataRef = useRef(data);
  const describeRef = useRef(describe);

  useEffect(() => {
    dataRef.current = data;
    describeRef.current = describe;
    const source = mapRef.current?.getSource(SOURCE_ID);
    if (source instanceof GeoJSONSource) {
      void source.setData(data);
    }
  }, [data, describe]);

  useEffect(() => {
    const container = containerRef.current;
    if (!container) {
      return;
    }
    ensurePmtilesProtocol();
    const map = new MapLibreMap({
      container,
      style: buildMapStyle(),
      center: VIETNAM_CENTER,
      zoom: 9,
      attributionControl: { customAttribution: MAP_VI.osmAttribution },
    });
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
      map.addLayer({
        id: 'fleet-labels',
        type: 'symbol',
        source: SOURCE_ID,
        layout: { 'text-field': ['get', 'plate'], 'text-offset': [0, 1.4], 'text-size': 12 },
      });
      const fit = dataRef.current.features;
      if (fit.length > 0) {
        const first = fit[0]?.geometry.coordinates ?? VIETNAM_CENTER;
        map.jumpTo({ center: first, zoom: 11 });
      }
    });
    map.on('click', 'fleet-points', (ev) => {
      const id: unknown = ev.features?.[0]?.properties['vehicleId'];
      if (typeof id === 'string') {
        new Popup().setLngLat(ev.lngLat).setText(describeRef.current(id)).addTo(map);
      }
    });
    mapRef.current = map;
    return () => {
      map.remove();
      mapRef.current = null;
    };
  }, []);

  return containerRef;
}
