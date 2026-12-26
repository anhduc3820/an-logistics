import {
  addProtocol,
  GeoJSONSource,
  Map as MapLibreMap,
  Marker,
  NavigationControl,
  type StyleSpecification,
} from 'maplibre-gl';
import '../../lib/maplibreWorker';
import { Protocol } from 'pmtiles';
import { useEffect, useRef } from 'react';
import { MASTERDATA_VI } from './vi';

let pmtilesProtocolRegistered = false;

export function ensurePmtilesProtocol() {
  if (pmtilesProtocolRegistered) {
    return;
  }
  const protocol = new Protocol();
  addProtocol('pmtiles', (params, abortController) => protocol.tile(params, abortController));
  pmtilesProtocolRegistered = true;
}

/** Tạo GeoJSON polygon hình tròn gần đúng quanh tâm (lat, lng) với bán kính mét. */
function circleGeoJson(lat: number, lng: number, radiusM: number) {
  const steps = 48;
  const coords: [number, number][] = [];
  const earthRadiusM = 6_371_000;
  const latRad = (lat * Math.PI) / 180;
  for (let i = 0; i <= steps; i += 1) {
    const angle = (i / steps) * 2 * Math.PI;
    const dLat = ((radiusM * Math.cos(angle)) / earthRadiusM) * (180 / Math.PI);
    const dLng =
      ((radiusM * Math.sin(angle)) / (earthRadiusM * Math.max(Math.cos(latRad), 0.01))) *
      (180 / Math.PI);
    coords.push([lng + dLng, lat + dLat]);
  }
  return {
    type: 'FeatureCollection' as const,
    features: [
      {
        type: 'Feature' as const,
        properties: {},
        geometry: { type: 'Polygon' as const, coordinates: [coords] },
      },
    ],
  };
}

export function hasPmtilesBasemap(): boolean {
  const pmtilesUrl = import.meta.env.VITE_PMTILES_URL as string | undefined;
  return Boolean(pmtilesUrl && pmtilesUrl.trim().length > 0);
}

/** Chỉ ghi nguồn OpenStreetMap khi có nền dựng từ dữ liệu đó, không ghi trên lưới trống (BUG-015). */
export function mapAttribution() {
  return hasPmtilesBasemap()
    ? { customAttribution: MASTERDATA_VI.locations.osmAttribution }
    : (false as const);
}

/** Lưới kinh/vĩ độ nội bộ quanh Việt Nam khi môi trường cục bộ chưa gắn file PMTiles (tuân thủ ADR-09, không gọi tile bên ngoài). */
function buildLocalGraticuleGeoJson() {
  const features: {
    type: 'Feature';
    properties: { major: boolean };
    geometry: { type: 'LineString'; coordinates: [number, number][] };
  }[] = [];
  const minLng = 102;
  const maxLng = 110;
  const minLat = 8;
  const maxLat = 24;
  const step = 0.05;
  for (let i = 0; i <= Math.round((maxLng - minLng) / step); i += 1) {
    const lng = Number((minLng + i * step).toFixed(4));
    features.push({
      type: 'Feature',
      properties: { major: i % 5 === 0 },
      geometry: {
        type: 'LineString',
        coordinates: [
          [lng, minLat],
          [lng, maxLat],
        ],
      },
    });
  }
  for (let i = 0; i <= Math.round((maxLat - minLat) / step); i += 1) {
    const lat = Number((minLat + i * step).toFixed(4));
    features.push({
      type: 'Feature',
      properties: { major: i % 5 === 0 },
      geometry: {
        type: 'LineString',
        coordinates: [
          [minLng, lat],
          [maxLng, lat],
        ],
      },
    });
  }
  return { type: 'FeatureCollection' as const, features };
}

export function buildMapStyle(): StyleSpecification {
  const pmtilesUrl = import.meta.env.VITE_PMTILES_URL as string | undefined;
  if (pmtilesUrl && pmtilesUrl.trim().length > 0) {
    const sourceUrl = pmtilesUrl.startsWith('pmtiles://') ? pmtilesUrl : `pmtiles://${pmtilesUrl}`;
    return {
      version: 8,
      sources: {
        vietnam: {
          type: 'vector',
          url: sourceUrl,
          attribution: MASTERDATA_VI.locations.osmAttribution,
        },
      },
      layers: [
        { id: 'bg', type: 'background', paint: { 'background-color': '#eef2f6' } },
        {
          id: 'roads',
          type: 'line',
          source: 'vietnam',
          'source-layer': 'roads',
          paint: { 'line-color': '#cbd5e1', 'line-width': 1.2 },
        },
      ],
    };
  }
  // Nền vector lưới toạ độ cục bộ khi chưa có file PMTiles (không gọi tile.openstreetmap.org, ADR-09)
  return {
    version: 8,
    sources: {
      graticule: {
        type: 'geojson',
        data: buildLocalGraticuleGeoJson(),
      },
    },
    layers: [
      { id: 'bg', type: 'background', paint: { 'background-color': '#f1f5f9' } },
      {
        id: 'graticule-minor',
        type: 'line',
        source: 'graticule',
        filter: ['==', ['get', 'major'], false],
        paint: { 'line-color': '#e2e8f0', 'line-width': 1 },
      },
      {
        id: 'graticule-major',
        type: 'line',
        source: 'graticule',
        filter: ['==', ['get', 'major'], true],
        paint: { 'line-color': '#cbd5e1', 'line-width': 1.4 },
      },
    ],
  };
}

export interface UseLocationMapOptions {
  readonly lat: number;
  readonly lng: number;
  /** Bỏ trống thì không vẽ vùng địa lý. */
  readonly radiusM?: number | undefined;
  readonly onPick: (lat: number, lng: number) => void;
}

export function useLocationMap({ lat, lng, radiusM, onPick }: UseLocationMapOptions) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<MapLibreMap | null>(null);
  const markerRef = useRef<Marker | null>(null);
  const initialPosRef = useRef({ lat, lng, radiusM });
  const onPickRef = useRef(onPick);

  useEffect(() => {
    onPickRef.current = onPick;
  }, [onPick]);

  useEffect(() => {
    const container = containerRef.current;
    if (!container) {
      return;
    }
    ensurePmtilesProtocol();
    const initial = initialPosRef.current;
    const map = new MapLibreMap({
      container,
      style: buildMapStyle(),
      center: [initial.lng, initial.lat],
      zoom: 14,
      attributionControl: mapAttribution(),
    });
    map.addControl(new NavigationControl({ showCompass: false }), 'top-right');

    const marker = new Marker({ draggable: true }).setLngLat([initial.lng, initial.lat]).addTo(map);
    marker.on('dragend', () => {
      const pos = marker.getLngLat();
      onPickRef.current(Number(pos.lat.toFixed(6)), Number(pos.lng.toFixed(6)));
    });

    map.on('click', (ev) => {
      marker.setLngLat(ev.lngLat);
      onPickRef.current(Number(ev.lngLat.lat.toFixed(6)), Number(ev.lngLat.lng.toFixed(6)));
    });

    map.on('load', () => {
      if (initial.radiusM === undefined) {
        return;
      }
      map.addSource('geofence', {
        type: 'geojson',
        data: circleGeoJson(initial.lat, initial.lng, initial.radiusM),
      });
      map.addLayer({
        id: 'geofence-fill',
        type: 'fill',
        source: 'geofence',
        paint: { 'fill-color': '#1677ff', 'fill-opacity': 0.16 },
      });
      map.addLayer({
        id: 'geofence-line',
        type: 'line',
        source: 'geofence',
        paint: { 'line-color': '#1677ff', 'line-width': 2 },
      });
    });

    mapRef.current = map;
    markerRef.current = marker;

    return () => {
      marker.remove();
      map.remove();
      mapRef.current = null;
      markerRef.current = null;
    };
  }, []);

  useEffect(() => {
    const map = mapRef.current;
    const marker = markerRef.current;
    if (!map || !marker) {
      return;
    }
    marker.setLngLat([lng, lat]);
    map.easeTo({ center: [lng, lat], duration: 250 });
    const src = map.getSource('geofence');
    if (radiusM !== undefined && src instanceof GeoJSONSource) {
      void src.setData(circleGeoJson(lat, lng, radiusM));
    }
  }, [lat, lng, radiusM]);

  return containerRef;
}
