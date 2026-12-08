import { formatDateTime, formatNumber, formatVolumeM3, formatWeightKg } from './format.js';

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

const TRIP_FIELDS: ReadonlyArray<[string, (trip: WaybillTrip) => string | null]> = [
  ['Mã chuyến', (t) => t.code],
  ['Đơn vị kinh doanh vận tải', (t) => t.operator.name],
  ['Số giấy phép kinh doanh vận tải', (t) => t.operator.transportLicenseNo],
  ['Địa chỉ đơn vị', (t) => t.operator.addressText],
  ['Điện thoại đơn vị', (t) => t.operator.phone],
  ['Biển số xe', (t) => t.vehiclePlate],
  ['Biển số rơ-moóc', (t) => t.trailerPlate],
  ['Họ tên lái xe', (t) => t.driverName],
  ['Thời gian đi dự kiến', (t) => (t.plannedStartAt ? formatDateTime(t.plannedStartAt) : null)],
  ['Thời gian đến dự kiến', (t) => (t.plannedEndAt ? formatDateTime(t.plannedEndAt) : null)],
];

const ORDER_FIELDS: ReadonlyArray<[string, (order: WaybillOrder) => string | null]> = [
  ['Người thuê vận tải', (o) => o.customerName],
  ['Số hợp đồng', (o) => o.contractCode],
  ['Loại hàng', (o) => o.cargoDescription],
  ['Khối lượng', (o) => (o.totalWeightKg === null ? null : formatWeightKg(o.totalWeightKg))],
  ['Thể tích', (o) => (o.totalVolumeM3 === null ? null : formatVolumeM3(o.totalVolumeM3))],
  ['Số kiện', (o) => (o.totalPackages === null ? null : formatNumber(o.totalPackages))],
];

function rows<T>(
  fields: ReadonlyArray<[string, (source: T) => string | null]>,
  source: T,
): WaybillRow[] {
  return fields.map(([label, read]) => ({ label, value: read(source) ?? '—' }));
}

export function buildWaybill(trip: WaybillTrip): Waybill {
  const stops = [...trip.stops].filter((s) => !GONE.has(s.status)).sort((a, b) => a.seq - b.seq);
  const carried = new Set(
    stops.flatMap((s) => s.tasks.filter((t) => !GONE.has(t.status)).map((t) => t.orderId)),
  );
  return {
    version: trip.waybillVersion,
    rows: rows(TRIP_FIELDS, trip),
    route: stops.map((s) => s.addressText ?? '—'),
    orders: trip.orders
      .filter((o) => carried.has(o.id))
      .map((o) => ({ code: o.code, rows: rows(ORDER_FIELDS, o) })),
  };
}
