import type { components } from '@tms/api-client';
import { toVietnamInput } from '@tms/domain';
import { z } from 'zod';
import type { OrderDetail } from '../orders/orderForm';
import { RECURRING_VI } from './vi';

export type RecurringOrderView = components['schemas']['RecurringOrderView'];
export type RecurringRequest = components['schemas']['RecurringOrderRequest'];
type TemplateBody = components['schemas']['RecurringTemplate'];
type TemplatePointBody = components['schemas']['TemplatePoint'];
type TemplateWindowBody = components['schemas']['TemplateWindow'];

const E = RECURRING_VI.errors;
const TIME = /^([01]\d|2[0-3]):[0-5]\d$/;
const optionalAmount = z.number().min(0, E.nonNegative).nullable();
const optionalCount = z.number().int(E.wholeNumber).min(0, E.nonNegative).nullable();
const optionalTime = z.string().refine((v) => v === '' || TIME.test(v), E.time);
const offset = z.number().int().min(0).max(7);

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
    fromTime: optionalTime,
    fromOffset: offset,
    toTime: optionalTime,
    toOffset: offset,
  })
  .superRefine((p, ctx) => {
    if (!p.partyId && !p.locationId && !p.addressText.trim()) {
      ctx.addIssue({ code: 'custom', path: ['addressText'], message: E.addressRequired });
    }
    if (
      p.fromTime &&
      p.toTime &&
      p.fromOffset * 1440 + minutes(p.fromTime) >= p.toOffset * 1440 + minutes(p.toTime)
    ) {
      ctx.addIssue({ code: 'custom', path: ['toTime'], message: E.window });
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

/** Ngày dạng dd/MM/yyyy (giờ Việt Nam) ↔ yyyy-MM-dd của máy chủ. */
const DMY = /^(\d{2})\/(\d{2})\/(\d{4})$/;
const dmyDate = z.string().regex(DMY, E.skipDate);

export const recurringFormSchema = z
  .object({
    name: z.string().trim().min(1, E.name).max(200),
    customerId: z.string().min(1, E.customerRequired),
    contractId: z.string(),
    weekdays: z.array(z.number().int().min(1).max(7)).min(1, E.weekdays),
    validFrom: z.string().min(1, E.validFrom),
    validTo: z.string(),
    skipDates: z.array(dmyDate),
    sourceChannel: z.enum(['PHONE', 'ZALO', 'WECHAT', 'EMAIL', 'OTHER']),
    customerRef: z.string().max(100),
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
  .superRefine((v, ctx) => {
    if (v.validTo && v.validTo < v.validFrom) {
      ctx.addIssue({ code: 'custom', path: ['validTo'], message: E.range });
    }
    const types = v.points.map((p) => p.type);
    if (!types.includes('PICKUP') || !types.includes('DELIVERY')) {
      ctx.addIssue({ code: 'custom', path: ['points'], message: E.pickupAndDelivery });
    } else if (
      types.indexOf('PICKUP') > types.indexOf('DELIVERY') ||
      types.lastIndexOf('PICKUP') > types.lastIndexOf('DELIVERY')
    ) {
      ctx.addIssue({ code: 'custom', path: ['points'], message: E.pickupBeforeDelivery });
    }
    const firstPickup = v.points.find((p) => p.type === 'PICKUP');
    if (firstPickup?.fromTime && firstPickup.fromOffset !== 0) {
      ctx.addIssue({ code: 'custom', path: ['points'], message: E.firstPickupSameDay });
    }
  });

export type RecurringFormValues = z.infer<typeof recurringFormSchema>;
export type RecurringPointValues = RecurringFormValues['points'][number];

function minutes(time: string): number {
  const [h = '0', m = '0'] = time.split(':');
  return Number(h) * 60 + Number(m);
}

export function emptyPoint(type: 'PICKUP' | 'DELIVERY'): RecurringPointValues {
  return {
    type,
    partyId: '',
    locationId: '',
    addressText: '',
    lat: null,
    lng: null,
    contactName: '',
    contactPhone: '',
    fromTime: '',
    fromOffset: 0,
    toTime: '',
    toOffset: 0,
  };
}

export function recurringDefaults(today: string): RecurringFormValues {
  return {
    name: '',
    customerId: '',
    contractId: '',
    weekdays: [1, 2, 3, 4, 5, 6],
    validFrom: today,
    validTo: '',
    skipDates: [],
    sourceChannel: 'PHONE',
    customerRef: '',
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

export function ymdToDmy(ymd: string): string {
  const [y = '', m = '', d = ''] = ymd.split('-');
  return `${d}/${m}/${y}`;
}

export function dmyToYmd(dmy: string): string {
  const match = DMY.exec(dmy);
  return match ? `${match[3] ?? ''}-${match[2] ?? ''}-${match[1] ?? ''}` : '';
}

function windowParts(w: TemplateWindowBody | undefined): { time: string; offset: number } {
  return { time: (w?.time ?? '').slice(0, 5), offset: w?.dayOffset ?? 0 };
}

export function toFormValues(view: RecurringOrderView): RecurringFormValues {
  const t: TemplateBody = view.template ?? {};
  return {
    name: view.name ?? '',
    customerId: view.customerId ?? '',
    contractId: view.contractId ?? '',
    weekdays: [...(view.weekdays ?? [])],
    validFrom: view.validFrom ?? '',
    validTo: view.validTo ?? '',
    skipDates: (view.skipDates ?? []).map(ymdToDmy),
    sourceChannel: t.sourceChannel ?? 'OTHER',
    customerRef: t.customerRef ?? '',
    requestedBy: t.requestedBy ?? '',
    requiredVehicleTypeId: t.requiredVehicleTypeId ?? '',
    requiredBodyType: t.requiredBodyType ?? '',
    cargoDescription: t.cargoDescription ?? '',
    totalWeightKg: t.totalWeightKg ?? null,
    totalVolumeM3: t.totalVolumeM3 ?? null,
    totalPackages: t.totalPackages ?? null,
    totalPallets: t.totalPallets ?? null,
    notes: t.notes ?? '',
    points: (t.points ?? []).map((p) => {
      const from = windowParts(p.windowFrom);
      const to = windowParts(p.windowTo);
      return {
        type: p.type ?? 'DELIVERY',
        partyId: p.partyId ?? '',
        locationId: p.locationId ?? '',
        addressText: p.addressText ?? '',
        lat: p.lat ?? null,
        lng: p.lng ?? null,
        contactName: p.contactName ?? '',
        contactPhone: p.contactPhone ?? '',
        fromTime: from.time,
        fromOffset: from.offset,
        toTime: to.time,
        toOffset: to.offset,
      };
    }),
    items: (t.items ?? []).map((i) => ({
      sku: i.sku ?? '',
      name: i.name ?? '',
      unit: i.unit ?? '',
      quantity: i.quantity ?? 0,
      weightKg: i.weightKg ?? null,
      volumeM3: i.volumeM3 ?? null,
    })),
  };
}

/** "Lưu đơn này thành định kỳ": lấy ngày của giờ lấy hàng đầu tiên làm mốc, các giờ khác thành giờ + lệch ngày. */
export function fromOrderDetail(detail: OrderDetail, today: string): RecurringFormValues {
  const order = detail.order;
  const points = [...(detail.points ?? [])]
    .filter(
      (p) =>
        !(detail.points ?? []).some(
          (q) => q.seq === p.seq && (q.attemptNo ?? 1) > (p.attemptNo ?? 1),
        ),
    )
    .sort((a, b) => (a.seq ?? 0) - (b.seq ?? 0));
  const firstPickup = points.find((p) => p.type === 'PICKUP');
  const baseDate = toVietnamInput(firstPickup?.windowFrom).slice(0, 10);
  const part = (iso: string | undefined) => {
    const local = toVietnamInput(iso);
    if (!local || !baseDate) {
      return { time: '', offset: 0 };
    }
    const days = Math.round(
      (Date.parse(`${local.slice(0, 10)}T00:00:00Z`) - Date.parse(`${baseDate}T00:00:00Z`)) /
        86_400_000,
    );
    return { time: local.slice(11, 16), offset: Math.max(0, Math.min(7, days)) };
  };
  return {
    ...recurringDefaults(today),
    name: order?.customerRef ?? order?.code ?? '',
    customerId: order?.customerId ?? '',
    contractId: order?.contractId ?? '',
    sourceChannel: order?.sourceChannel ?? 'PHONE',
    requestedBy: detail.requestedBy ?? '',
    requiredVehicleTypeId: detail.requiredVehicleTypeId ?? '',
    requiredBodyType: detail.requiredBodyType ?? '',
    cargoDescription: detail.cargoDescription ?? '',
    totalWeightKg: order?.totalWeightKg ?? null,
    totalVolumeM3: order?.totalVolumeM3 ?? null,
    totalPackages: order?.totalPackages ?? null,
    totalPallets: order?.totalPallets ?? null,
    points: points.map((p) => {
      const from = part(p.windowFrom);
      const to = part(p.windowTo);
      return {
        type: p.type ?? 'DELIVERY',
        partyId: p.partyId ?? '',
        locationId: p.locationId ?? '',
        addressText: p.addressText ?? '',
        lat: p.lat ?? null,
        lng: p.lng ?? null,
        contactName: p.contactName ?? '',
        contactPhone: p.contactPhone ?? '',
        fromTime: from.time,
        fromOffset: from.offset,
        toTime: to.time,
        toOffset: to.offset,
      };
    }),
    items: (detail.items ?? []).map((i) => ({
      sku: i.sku ?? '',
      name: i.name ?? '',
      unit: i.unit ?? '',
      quantity: i.quantity ?? 1,
      weightKg: i.weightKg ?? null,
      volumeM3: i.volumeM3 ?? null,
    })),
  };
}

function window(time: string, dayOffset: number): TemplateWindowBody | undefined {
  return time ? { time, dayOffset } : undefined;
}

/** Bỏ các trường rỗng: máy chủ coi thiếu trường và `null` như nhau. */
function compact<T extends object>(value: T): { [K in keyof T]?: Exclude<T[K], null | undefined> } {
  return Object.fromEntries(
    Object.entries(value).filter(([, v]) => v !== null && v !== '' && v !== undefined),
  ) as { [K in keyof T]?: Exclude<T[K], null | undefined> };
}

export function toRequest(values: RecurringFormValues, version?: number): RecurringRequest {
  const points: TemplatePointBody[] = values.points.map((p, index) => ({
    ...compact({
      partyId: p.partyId,
      locationId: p.locationId,
      addressText: p.addressText,
      lat: p.lat,
      lng: p.lng,
      contactName: p.contactName,
      contactPhone: p.contactPhone,
      windowFrom: window(p.fromTime, p.fromOffset),
      windowTo: window(p.toTime, p.toOffset),
    }),
    seq: index + 1,
    type: p.type,
  }));
  const template: TemplateBody = {
    ...compact({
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
    type: 'DELIVERY',
    sourceChannel: values.sourceChannel,
    points,
    items: values.items.map((i, index) => ({
      ...compact(i),
      seq: index + 1,
      name: i.name,
      unit: i.unit,
      quantity: i.quantity,
    })),
  };
  return {
    name: values.name.trim(),
    customerId: values.customerId,
    ...(values.contractId ? { contractId: values.contractId } : {}),
    template,
    weekdays: [...values.weekdays].sort((a, b) => a - b),
    validFrom: values.validFrom,
    ...(values.validTo ? { validTo: values.validTo } : {}),
    skipDates: values.skipDates.map(dmyToYmd),
    ...(version === undefined ? {} : { version }),
  };
}
