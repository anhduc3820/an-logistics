import { formatDateTime, formatNumber, formatVolumeM3, formatWeightKg } from './format.js';
import fields from './waybill-fields.json' with { type: 'json' };

/**
 * Mẫu giấy vận tải hiển thị trên app (Đ-18). Danh sách trường đang là DỰ KIẾN, chờ đối chiếu nguyên văn
 * Nghị định 158/2024/NĐ-CP (đã sửa bởi Nghị định 218/2026/NĐ-CP) trước M1. Văn bản đổi thì chỉ sửa ở đây.
 */
export interface WaybillOrder {
  id: string;
  code: string;
  customerName: string | null;
  contractCode: string | null;
  cargoDescription: string | null;
  totalWeightKg: number | null;
  totalVolumeM3: number | null;
  totalPackages: number | null;
}

export interface WaybillTrip {
  code: string;
  waybillVersion: number;
  plannedStartAt: string | null;
  plannedEndAt: string | null;
  operator: {
    name: string;
    transportLicenseNo: string | null;
    addressText: string | null;
    phone: string | null;
  };
  vehiclePlate: string | null;
  trailerPlate: string | null;
  driverName: string | null;
  orders: WaybillOrder[];
  stops: Array<{
    seq: number;
    addressText: string | null;
    status: string;
    tasks: Array<{ orderId: string; status: string }>;
  }>;
}

export interface WaybillRow {
  label: string;
  value: string;
}

export interface Waybill {
  version: number;
  rows: WaybillRow[];
  /** Điểm đầu, các điểm dừng, điểm cuối. */
  route: string[];
  orders: Array<{ code: string; rows: WaybillRow[] }>;
}

const GONE = new Set(['CANCELLED', 'TRANSFERRED', 'SKIPPED']);

// Khoá, thứ tự và nhãn nằm trong waybill-fields.json, dùng chung với giấy vận tải PDF ở máy chủ (Đ-18)
const TRIP_READERS: Record<string, (trip: WaybillTrip) => string | null> = {
  tripCode: (t) => t.code,
  operatorName: (t) => t.operator.name,
  transportLicenseNo: (t) => t.operator.transportLicenseNo,
  operatorAddress: (t) => t.operator.addressText,
  operatorPhone: (t) => t.operator.phone,
  vehiclePlate: (t) => t.vehiclePlate,
  trailerPlate: (t) => t.trailerPlate,
  driverName: (t) => t.driverName,
  plannedStartAt: (t) => (t.plannedStartAt ? formatDateTime(t.plannedStartAt) : null),
  plannedEndAt: (t) => (t.plannedEndAt ? formatDateTime(t.plannedEndAt) : null),
};

const ORDER_READERS: Record<string, (order: WaybillOrder) => string | null> = {
  customerName: (o) => o.customerName,
  contractCode: (o) => o.contractCode,
  cargoDescription: (o) => o.cargoDescription,
  totalWeightKg: (o) => (o.totalWeightKg === null ? null : formatWeightKg(o.totalWeightKg)),
  totalVolumeM3: (o) => (o.totalVolumeM3 === null ? null : formatVolumeM3(o.totalVolumeM3)),
  totalPackages: (o) => (o.totalPackages === null ? null : formatNumber(o.totalPackages)),
};

function rows<T>(
  fields: ReadonlyArray<{ key: string; label: string }>,
  readers: Record<string, (source: T) => string | null>,
  source: T,
): WaybillRow[] {
  return fields.map(({ key, label }) => ({ label, value: readers[key]?.(source) ?? '—' }));
}

export function buildWaybill(trip: WaybillTrip): Waybill {
  const stops = [...trip.stops].filter((s) => !GONE.has(s.status)).sort((a, b) => a.seq - b.seq);
  const carried = new Set(
    stops.flatMap((s) => s.tasks.filter((t) => !GONE.has(t.status)).map((t) => t.orderId)),
  );
  return {
    version: trip.waybillVersion,
    rows: rows(fields.trip, TRIP_READERS, trip),
    route: stops.map((s) => s.addressText ?? '—'),
    orders: trip.orders
      .filter((o) => carried.has(o.id))
      .map((o) => ({ code: o.code, rows: rows(fields.order, ORDER_READERS, o) })),
  };
}
