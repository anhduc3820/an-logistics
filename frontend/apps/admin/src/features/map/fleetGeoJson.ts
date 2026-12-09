import type { components } from '@tms/api-client';

type VehiclePosition = components['schemas']['VehiclePosition'];
type BoardTrip = components['schemas']['BoardTripView'];
type BoardVehicle = components['schemas']['BoardVehicleView'];

export interface FleetFeatureProperties {
  readonly vehicleId: string;
  readonly plate: string;
  readonly source: string;
  readonly recordedAt: string;
  readonly tripCode: string | null;
  readonly tripStatus: string | null;
  readonly nextStopAddress: string | null;
}

export interface FleetFeature {
  readonly type: 'Feature';
  readonly properties: FleetFeatureProperties;
  readonly geometry: { readonly type: 'Point'; readonly coordinates: [number, number] };
}

export interface FleetFeatureCollection {
  readonly type: 'FeatureCollection';
  readonly features: FleetFeature[];
}

/** Chuyến còn liên quan tới xe trên bản đồ: ưu tiên chuyến đang chạy, rồi tới chuyến đã gửi. */
const TRIP_RANK: Record<string, number> = {
  IN_PROGRESS: 0,
  TRANSFERRED: 1,
  ACCEPTED: 2,
  DISPATCHED: 3,
};

function currentTrip(trips: readonly BoardTrip[], vehicleId: string): BoardTrip | undefined {
  return trips
    .filter((t) => t.vehicleId === vehicleId && t.status !== undefined && t.status in TRIP_RANK)
    .sort((a, b) => (TRIP_RANK[a.status ?? ''] ?? 9) - (TRIP_RANK[b.status ?? ''] ?? 9))[0];
}

/**
 * Ghép vị trí mới nhất (`/fleet-map`) với trạng thái chuyến và điểm kế tiếp (`/dispatch-board`) theo `vehicleId`
 * (Đ-24): hai phân hệ không gọi nhau nên giao diện ghép.
 */
export function buildFleetGeoJson(
  positions: readonly VehiclePosition[],
  vehicles: readonly BoardVehicle[],
  trips: readonly BoardTrip[],
): FleetFeatureCollection {
  const plates = new Map(vehicles.map((v) => [v.id, v.plate]));
  const features: FleetFeature[] = [];
  for (const p of positions) {
    if (
      p.vehicleId === undefined ||
      p.lat === undefined ||
      p.lon === undefined ||
      p.source === undefined ||
      p.recordedAt === undefined
    ) {
      continue;
    }
    const trip = currentTrip(trips, p.vehicleId);
    features.push({
      type: 'Feature',
      properties: {
        vehicleId: p.vehicleId,
        plate: plates.get(p.vehicleId) ?? p.vehicleId.slice(0, 8),
        source: p.source,
        recordedAt: p.recordedAt,
        tripCode: trip?.code ?? null,
        tripStatus: trip?.status ?? null,
        nextStopAddress: trip?.nextStopAddress ?? null,
      },
      geometry: { type: 'Point', coordinates: [p.lon, p.lat] },
    });
  }
  return { type: 'FeatureCollection', features };
}
