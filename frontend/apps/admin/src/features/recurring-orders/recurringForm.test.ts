import { describe, expect, it } from 'vitest';
import type { OrderDetail } from '../orders/orderForm';
import {
  dmyToYmd,
  emptyPoint,
  fromOrderDetail,
  recurringDefaults,
  recurringFormSchema,
  type RecurringFormValues,
  toFormValues,
  toRequest,
  ymdToDmy,
} from './recurringForm';
import { RECURRING_VI } from './vi';

function valid(): RecurringFormValues {
  return {
    ...recurringDefaults('2026-12-16'),
    name: 'Tuyến Long Hậu – Đại lý A',
    customerId: 'c1',
    points: [
      { ...emptyPoint('PICKUP'), addressText: 'Kho Long Hậu', fromTime: '08:00', toTime: '10:00' },
      { ...emptyPoint('DELIVERY'), addressText: 'Đại lý A', fromTime: '01:00', fromOffset: 1 },
    ],
  };
}

describe('recurringFormSchema', () => {
  it('chấp nhận mẫu hợp lệ', () => {
    expect(recurringFormSchema.safeParse(valid()).success).toBe(true);
  });

  it('bắt buộc tên, khách hàng và ít nhất một thứ trong tuần', () => {
    const result = recurringFormSchema.safeParse({
      ...valid(),
      name: ' ',
      customerId: '',
      weekdays: [],
    });
    expect(result.success).toBe(false);
    const messages = result.error?.issues.map((i) => i.message) ?? [];
    expect(messages).toContain(RECURRING_VI.errors.name);
    expect(messages).toContain(RECURRING_VI.errors.customerRequired);
    expect(messages).toContain(RECURRING_VI.errors.weekdays);
  });

  it('ngày kết thúc phải không trước ngày bắt đầu', () => {
    const result = recurringFormSchema.safeParse({ ...valid(), validTo: '2026-12-01' });
    expect(result.error?.issues.map((i) => i.message)).toContain(RECURRING_VI.errors.range);
  });

  it('ngày nghỉ phải có dạng dd/MM/yyyy', () => {
    const bad = recurringFormSchema.safeParse({ ...valid(), skipDates: ['2026-12-25'] });
    expect(bad.success).toBe(false);
    expect(recurringFormSchema.safeParse({ ...valid(), skipDates: ['25/12/2026'] }).success).toBe(
      true,
    );
  });

  it('điểm lấy đầu tiên phải ở ngày lấy hàng', () => {
    const v = valid();
    v.points[0] = { ...emptyPoint('PICKUP'), addressText: 'Kho', fromTime: '08:00', fromOffset: 1 };
    expect(recurringFormSchema.safeParse(v).error?.issues.map((i) => i.message)).toContain(
      RECURRING_VI.errors.firstPickupSameDay,
    );
  });

  it('giờ kết thúc phải sau giờ bắt đầu, tính cả lệch ngày', () => {
    const v = valid();
    v.points[1] = {
      ...emptyPoint('DELIVERY'),
      addressText: 'Đại lý',
      fromTime: '23:00',
      toTime: '01:00',
      toOffset: 1,
    };
    expect(recurringFormSchema.safeParse(v).success).toBe(true);
    v.points[1] = { ...v.points[1], toOffset: 0 };
    expect(recurringFormSchema.safeParse(v).success).toBe(false);
  });

  it('cần ít nhất một điểm lấy và một điểm giao, lấy trước giao', () => {
    const only = {
      ...valid(),
      points: [valid().points[0] as RecurringFormValues['points'][number]],
    };
    expect(recurringFormSchema.safeParse(only).error?.issues.map((i) => i.message)).toContain(
      RECURRING_VI.errors.pickupAndDelivery,
    );
    const reversed = { ...valid(), points: [...valid().points].reverse() };
    expect(recurringFormSchema.safeParse(reversed).error?.issues.map((i) => i.message)).toContain(
      RECURRING_VI.errors.pickupBeforeDelivery,
    );
  });
});

describe('toRequest', () => {
  it('đổi ngày nghỉ sang yyyy-MM-dd, sắp thứ, bỏ trường rỗng và đánh số điểm', () => {
    const body = toRequest({ ...valid(), weekdays: [5, 1, 3], skipDates: ['25/12/2026'] });
    expect(body.skipDates).toEqual(['2026-12-25']);
    expect(body.weekdays).toEqual([1, 3, 5]);
    expect(body.contractId).toBeUndefined();
    expect(body.validTo).toBeUndefined();
    expect(body.template.points?.map((p) => p.seq)).toEqual([1, 2]);
    expect(body.template.points?.[0]?.windowFrom).toEqual({ time: '08:00', dayOffset: 0 });
    expect(body.template.points?.[1]?.windowTo).toBeUndefined();
    expect(body.version).toBeUndefined();
  });

  it('gửi version khi sửa', () => {
    expect(toRequest(valid(), 3).version).toBe(3);
  });

  it('đi vòng: toFormValues(toRequest(x)) giữ nguyên nội dung', () => {
    const original = valid();
    const view = {
      ...toRequest(original, 0),
      id: 'r1',
      status: 'ACTIVE' as const,
      recentRuns: [],
      version: 0,
    };
    const back = toFormValues(view);
    expect(back.name).toBe(original.name);
    expect(back.points.map((p) => [p.type, p.addressText, p.fromTime, p.fromOffset])).toEqual(
      original.points.map((p) => [p.type, p.addressText, p.fromTime, p.fromOffset]),
    );
  });
});

describe('ngày dd/MM/yyyy', () => {
  it('đổi qua lại', () => {
    expect(ymdToDmy('2026-12-25')).toBe('25/12/2026');
    expect(dmyToYmd('25/12/2026')).toBe('2026-12-25');
    expect(dmyToYmd('abc')).toBe('');
  });
});

describe('fromOrderDetail', () => {
  it('lấy ngày điểm lấy đầu làm mốc, giờ khác thành giờ + lệch ngày (giờ Việt Nam)', () => {
    const detail = {
      order: { customerId: 'c1', customerRef: 'REF-1', code: 'DH-1', sourceChannel: 'ZALO' },
      points: [
        {
          seq: 1,
          type: 'PICKUP',
          addressText: 'Kho',
          windowFrom: '2026-12-16T01:00:00Z', // 08:00 giờ Việt Nam
          windowTo: '2026-12-16T03:00:00Z',
        },
        {
          seq: 2,
          type: 'DELIVERY',
          addressText: 'Đại lý',
          windowFrom: '2026-12-16T18:00:00Z', // 01:00 ngày 17 giờ Việt Nam
        },
      ],
      items: [{ seq: 1, name: 'Bao', unit: 'bao', quantity: 10 }],
    } as unknown as OrderDetail;
    const v = fromOrderDetail(detail, '2026-12-16');
    expect(v.name).toBe('REF-1');
    expect(v.sourceChannel).toBe('ZALO');
    expect(v.points[0]).toMatchObject({ fromTime: '08:00', fromOffset: 0, toTime: '10:00' });
    expect(v.points[1]).toMatchObject({ fromTime: '01:00', fromOffset: 1, toTime: '' });
    expect(v.items).toHaveLength(1);
    expect(recurringFormSchema.safeParse(v).success).toBe(true);
  });
});
