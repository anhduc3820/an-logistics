import type { components } from '@tms/api-client';
import { fromVietnamInput, toVietnamInput } from '@tms/domain';
import { z } from 'zod';
import { ORDERS_VI } from './vi';

export type OrderDetail = components['schemas']['OrderDetailView'];
export type OrderPoint = components['schemas']['OrderPointView'];
export type OrderItem = components['schemas']['OrderItemView'];
export type PointRequest = components['schemas']['OrderPointRequest'];
export type ItemRequest = components['schemas']['OrderItemRequest'];

const E = ORDERS_VI.errors;
const optionalAmount = z.number().min(0, E.nonNegative).nullable();
const optionalCount = z.number().int(E.wholeNumber).min(0, E.nonNegative).nullable();

const pointSchema = z
  .object({
    type: z.enum(['PICKUP', 'DELIVERY']),
    partyId: z.string(),
    locationId: z.string(),
    addressText: z.string().max(300),
    lat: z.number().nullable(),
    lng: z.number().nullable(),
    contactName: z.string().max(120),
    contactPhone: z.string().max(30),
    windowFrom: z.string(),
    windowTo: z.string(),
  })
  .superRefine((p, ctx) => {
    if (!p.partyId && !p.locationId && !p.addressText.trim()) {
      ctx.addIssue({ code: 'custom', path: ['addressText'], message: E.addressRequired });
    }
    if (p.windowFrom && p.windowTo && p.windowFrom >= p.windowTo) {
      ctx.addIssue({ code: 'custom', path: ['windowTo'], message: E.window });
    }
  });

const itemSchema = z.object({
  sku: z.string().max(60),
  name: z.string().trim().min(1, E.itemName).max(200),
  unit: z.string().trim().min(1, E.unit).max(30),
  quantity: z.number(E.quantity).positive(E.quantity),
  weightKg: optionalAmount,
  volumeM3: optionalAmount,
});

export const orderFormSchema = z
  .object({
    type: z.enum(['DELIVERY', 'RETURN', 'TRANSFER']),
    customerId: z.string().min(1, E.customerRequired),
    contractId: z.string(),
    customerRef: z.string().max(100),
    sourceChannel: z.enum(['PHONE', 'ZALO', 'WECHAT', 'EMAIL', 'OTHER']),
    requestedBy: z.string().max(120),
    requiredVehicleTypeId: z.string(),
    requiredBodyType: z.string().max(60),
    cargoDescription: z.string().max(500),
    totalWeightKg: optionalAmount,
    totalVolumeM3: optionalAmount,
    totalPackages: optionalCount,
    totalPallets: optionalCount,
    notes: z.string().max(1000),
    points: z.array(pointSchema),
    items: z.array(itemSchema),
  })
  .superRefine((order, ctx) => {
    const types = order.points.map((p) => p.type);
    if (!types.includes('PICKUP') || !types.includes('DELIVERY')) {
      ctx.addIssue({ code: 'custom', path: ['points'], message: E.pickupAndDelivery });
    } else if (
      types.indexOf('PICKUP') > types.indexOf('DELIVERY') ||
      types.lastIndexOf('PICKUP') > types.lastIndexOf('DELIVERY')
    ) {
      ctx.addIssue({ code: 'custom', path: ['points'], message: E.pickupBeforeDelivery });
    }
  });

export type OrderFormValues = z.infer<typeof orderFormSchema>;
export type PointFormValues = OrderFormValues['points'][number];

export function emptyPoint(type: 'PICKUP' | 'DELIVERY'): PointFormValues {
  return {
    type,
    partyId: '',
    locationId: '',
    addressText: '',
    lat: null,
    lng: null,
    contactName: '',
    contactPhone: '',
    windowFrom: '',
    windowTo: '',
  };
}

export function orderFormDefaults(): OrderFormValues {
  return {
    type: 'DELIVERY',
    customerId: '',
    contractId: '',
    customerRef: '',
    sourceChannel: 'PHONE',
    requestedBy: '',
    requiredVehicleTypeId: '',
    requiredBodyType: '',
    cargoDescription: '',
    totalWeightKg: null,
    totalVolumeM3: null,
    totalPackages: null,
    totalPallets: null,
    notes: '',
    points: [emptyPoint('PICKUP'), emptyPoint('DELIVERY')],
    items: [],
  };
}

const FINISHED_POINTS = ['DONE', 'DONE_WITH_ISSUES', 'FAILED', 'CANCELLED'];

/**
 * Điểm hẹn lại được, xét lượt mới nhất: điểm giao chưa thuộc chuyến hoặc đã thất bại (BR-05, Đ-37); điểm lấy đã thất
 * bại khi còn việc giao chưa kết thúc (Đ-63).
 */
export function reschedulablePoints(points: readonly OrderPoint[]): OrderPoint[] {
  const latest = latestAttempts(points);
  const deliveryOpen = latest.some(
    (p) => p.type === 'DELIVERY' && !FINISHED_POINTS.includes(p.status ?? ''),
  );
  return latest.filter((p) =>
    p.type === 'PICKUP'
      ? p.status === 'FAILED' && deliveryOpen
      : ['UNPLANNED', 'FAILED'].includes(p.status ?? ''),
  );
}

/** Lượt mới nhất của từng điểm (điểm đã hẹn lại giữ cả lượt cũ). */
export function latestAttempts(points: readonly OrderPoint[]): OrderPoint[] {
  return points
    .filter((p) => !points.some((q) => q.seq === p.seq && (q.attemptNo ?? 1) > (p.attemptNo ?? 1)))
    .sort((a, b) => (a.seq ?? 0) - (b.seq ?? 0));
}

export function toFormValues(detail: OrderDetail): OrderFormValues {
  const order = detail.order;
  return {
    type: order?.type ?? 'DELIVERY',
    customerId: order?.customerId ?? '',
    contractId: order?.contractId ?? '',
    customerRef: order?.customerRef ?? '',
    sourceChannel: order?.sourceChannel ?? 'PHONE',
    requestedBy: detail.requestedBy ?? '',
    requiredVehicleTypeId: detail.requiredVehicleTypeId ?? '',
    requiredBodyType: detail.requiredBodyType ?? '',
    cargoDescription: detail.cargoDescription ?? '',
    totalWeightKg: order?.totalWeightKg ?? null,
    totalVolumeM3: order?.totalVolumeM3 ?? null,
    totalPackages: order?.totalPackages ?? null,
    totalPallets: order?.totalPallets ?? null,
    notes: detail.notes ?? '',
    points: latestAttempts(detail.points ?? []).map((p) => ({
      type: p.type ?? 'DELIVERY',
      partyId: p.partyId ?? '',
      locationId: p.locationId ?? '',
      addressText: p.addressText ?? '',
      lat: p.lat ?? null,
      lng: p.lng ?? null,
      contactName: p.contactName ?? '',
      contactPhone: p.contactPhone ?? '',
      windowFrom: toVietnamInput(p.windowFrom),
      windowTo: toVietnamInput(p.windowTo),
    })),
    items: (detail.items ?? []).map((i) => ({
      sku: i.sku ?? '',
      name: i.name ?? '',
      unit: i.unit ?? '',
      quantity: i.quantity ?? 0,
      weightKg: i.weightKg ?? null,
      volumeM3: i.volumeM3 ?? null,
    })),
  };
}

/** "Tạo đơn tương tự": giữ nội dung đơn, bỏ những gì chỉ đúng cho lần đặt cũ. */
export function copyFormValues(detail: OrderDetail): OrderFormValues {
  const values = toFormValues(detail);
  return {
    ...values,
    customerRef: '',
    notes: '',
    points: values.points.map((p) => ({ ...p, windowFrom: '', windowTo: '' })),
  };
}

/** Bỏ các trường rỗng: máy chủ coi thiếu trường và `null` như nhau. */
function compact<T extends object>(value: T): { [K in keyof T]?: Exclude<T[K], null | undefined> } {
  return Object.fromEntries(
    Object.entries(value).filter(([, v]) => v !== null && v !== '' && v !== undefined),
  ) as { [K in keyof T]?: Exclude<T[K], null | undefined> };
}

export function pointRequests(points: readonly PointFormValues[]): PointRequest[] {
  return points.map((p, index) => ({
    ...compact({
      ...p,
      windowFrom: fromVietnamInput(p.windowFrom),
      windowTo: fromVietnamInput(p.windowTo),
    }),
    seq: index + 1,
    type: p.type,
  }));
}

export function itemRequests(items: OrderFormValues['items']): ItemRequest[] {
  return items.map((i, index) => ({
    ...compact(i),
    seq: index + 1,
    name: i.name,
    unit: i.unit,
    quantity: i.quantity,
  }));
}

/** Phần đầu đơn dùng chung cho tạo và sửa (không gồm khách hàng, loại đơn, điểm, dòng hàng). */
export function headerRequest(values: OrderFormValues) {
  return {
    ...compact({
      contractId: values.contractId,
      customerRef: values.customerRef,
      requestedBy: values.requestedBy,
      requiredVehicleTypeId: values.requiredVehicleTypeId,
      requiredBodyType: values.requiredBodyType,
      cargoDescription: values.cargoDescription,
      totalWeightKg: values.totalWeightKg,
      totalVolumeM3: values.totalVolumeM3,
      totalPackages: values.totalPackages,
      totalPallets: values.totalPallets,
      notes: values.notes,
    }),
    sourceChannel: values.sourceChannel,
  };
}

/** Giữ nguyên điểm đã lưu (tới từng giây) khi đơn không còn cho đổi nội dung (Đ-35). */
export function storedPointRequests(points: readonly OrderPoint[]): PointRequest[] {
  return latestAttempts(points).map((p) => ({
    ...compact({
      partyId: p.partyId,
      locationId: p.locationId,
      addressText: p.addressText,
      lat: p.lat,
      lng: p.lng,
      contactName: p.contactName,
      contactPhone: p.contactPhone,
      windowFrom: p.windowFrom,
      windowTo: p.windowTo,
    }),
    seq: p.seq ?? 0,
    type: p.type ?? 'DELIVERY',
  }));
}

export function storedItemRequests(items: readonly OrderItem[]): ItemRequest[] {
  return items.map((i) => ({
    ...compact({ sku: i.sku, weightKg: i.weightKg, volumeM3: i.volumeM3 }),
    seq: i.seq ?? 0,
    name: i.name ?? '',
    unit: i.unit ?? '',
    quantity: i.quantity ?? 0,
  }));
}

export interface SplitRow {
  weightKg: number | null;
  volumeM3: number | null;
  packages: number | null;
  pallets: number | null;
}

interface Totals {
  totalWeightKg?: number | null;
  totalVolumeM3?: number | null;
  totalPackages?: number | null;
  totalPallets?: number | null;
  status?: string;
}

/** Phần chưa tách của đơn cha; `null` khi đơn cha không khai số đó. */
export function remainingQuantities(
  parent: Totals,
  children: readonly Totals[],
  rows: readonly SplitRow[],
): SplitRow {
  const live = children.filter((c) => c.status !== 'CANCELLED');
  const left = (total: keyof Omit<Totals, 'status'>, field: keyof SplitRow): number | null => {
    const start = parent[total];
    // Máy chủ trả `null` cho số đơn cha không khai; số đó không bị giới hạn
    if (start === undefined || start === null) {
      return null;
    }
    const used =
      live.reduce((sum, c) => sum + (c[total] ?? 0), 0) +
      rows.reduce((sum, r) => sum + (r[field] ?? 0), 0);
    return Math.round((start - used) * 1000) / 1000;
  };
  return {
    weightKg: left('totalWeightKg', 'weightKg'),
    volumeM3: left('totalVolumeM3', 'volumeM3'),
    packages: left('totalPackages', 'packages'),
    pallets: left('totalPallets', 'pallets'),
  };
}

/** Đọc số gõ kiểu Việt Nam (`8.450,5`): bỏ dấu chấm ngăn nghìn, dấu phẩy là phần thập phân. */
export function parseVietnamNumber(text: string | undefined): number {
  // InputNumber nhận chuỗi từ parser dù kiểu khai báo là số; chuỗi rỗng phải giữ rỗng, không thành 0
  return (text ?? '').replace(/\./g, '').replace(',', '.') as unknown as number;
}
