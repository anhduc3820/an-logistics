import { describe, expect, it } from 'vitest';
import {
  reschedulablePoints,
  copyFormValues,
  emptyPoint,
  orderFormDefaults,
  orderFormSchema,
  parseVietnamNumber,
  remainingQuantities,
} from './orderForm';
import { ORDERS_VI } from './vi';

function valid() {
  return {
    ...orderFormDefaults(),
    customerId: 'c1',
    points: [
      { ...emptyPoint('PICKUP'), addressText: 'Kho A' },
      { ...emptyPoint('DELIVERY'), addressText: 'Đại lý B' },
    ],
  };
}

function messages(value: unknown): string[] {
  const result = orderFormSchema.safeParse(value);
  return result.success ? [] : result.error.issues.map((i) => i.message);
}

describe('order form (BR-01, BR-02)', () => {
  it('BR01_acceptsManualAddress', () => {
    expect(messages(valid())).toEqual([]);
  });

  it('ORD01_acceptsWeChatChannel', () => {
    expect(messages({ ...valid(), sourceChannel: 'WECHAT' })).toEqual([]);
  });

  it('BR01_requiresCustomerAndAddress', () => {
    const value = valid();
    value.customerId = '';
    value.points[1] = emptyPoint('DELIVERY');
    expect(messages(value)).toEqual([
      ORDERS_VI.errors.customerRequired,
      ORDERS_VI.errors.addressRequired,
    ]);
  });

  it('BR02_requiresPickupAndDelivery', () => {
    const value = valid();
    value.points = value.points.slice(0, 1);
    expect(messages(value)).toContain(ORDERS_VI.errors.pickupAndDelivery);
  });

  it('BR02_pickupBeforeDelivery', () => {
    const value = valid();
    value.points.reverse();
    expect(messages(value)).toContain(ORDERS_VI.errors.pickupBeforeDelivery);
  });

  it('BR02_windowFromBeforeTo', () => {
    const value = valid();
    value.points[0] = {
      ...emptyPoint('PICKUP'),
      addressText: 'Kho A',
      windowFrom: '2026-12-08T10:00',
      windowTo: '2026-12-08T09:00',
    };
    expect(messages(value)).toContain(ORDERS_VI.errors.window);
  });
});

describe('reschedulable deliveries (BR-05)', () => {
  it('BR05_offersOnlyUnplannedOrFailedDeliveries', () => {
    const point = (seq: number, status: 'UNPLANNED' | 'PLANNED' | 'IN_PROGRESS' | 'FAILED') => ({
      seq,
      status,
      type: 'DELIVERY' as const,
    });

    const result = reschedulablePoints([
      point(1, 'UNPLANNED'),
      point(2, 'PLANNED'),
      point(3, 'IN_PROGRESS'),
      point(4, 'FAILED'),
    ]);

    expect(result.map((p) => p.seq)).toEqual([1, 4]);
  });

  it('DEC08_offersAFailedPickupOnlyWhileADeliveryIsOpen', () => {
    const pickup = (status: 'UNPLANNED' | 'FAILED') => ({
      seq: 1,
      status,
      type: 'PICKUP' as const,
    });
    const delivery = (status: 'UNPLANNED' | 'PLANNED' | 'DONE') => ({
      seq: 2,
      status,
      type: 'DELIVERY' as const,
    });
    const seqs = (points: Parameters<typeof reschedulablePoints>[0]) =>
      reschedulablePoints(points).map((p) => p.seq);

    expect(seqs([pickup('FAILED'), delivery('PLANNED')])).toEqual([1]);
    expect(seqs([pickup('FAILED'), delivery('DONE')])).toEqual([]);
    expect(seqs([pickup('UNPLANNED'), delivery('UNPLANNED')])).toEqual([2]);
  });
});

describe('Vietnamese number input', () => {
  it('reads dots as thousands separators and a comma as decimals', () => {
    expect(String(parseVietnamNumber('1.000'))).toBe('1000');
    expect(String(parseVietnamNumber('8.450,5'))).toBe('8450.5');
    expect(String(parseVietnamNumber(''))).toBe('');
  });
});

describe('split remaining (BR-03)', () => {
  it('treats a quantity the parent leaves blank as unlimited', () => {
    const remaining = remainingQuantities(
      { totalWeightKg: null, totalVolumeM3: null },
      [],
      [{ weightKg: 5, volumeM3: 2, packages: null, pallets: null }],
    );
    expect(remaining).toEqual({ weightKg: null, volumeM3: null, packages: null, pallets: null });
  });

  it('subtracts existing non-cancelled children and new rows', () => {
    const remaining = remainingQuantities(
      { totalWeightKg: 10, totalPackages: 8 },
      [
        { totalWeightKg: 3.1, totalPackages: 2, status: 'UNASSIGNED' },
        { totalWeightKg: 100, status: 'CANCELLED' },
      ],
      [{ weightKg: 3.2, volumeM3: null, packages: 1, pallets: null }],
    );
    expect(remaining).toEqual({ weightKg: 3.7, volumeM3: null, packages: 5, pallets: null });
  });
});

describe('tạo đơn tương tự (ORD-01)', () => {
  it('giữ khách, điểm, hàng; bỏ mã tham chiếu, ghi chú, khung giờ', () => {
    const copy = copyFormValues({
      order: { customerId: 'c1', contractId: 'k1', customerRef: 'PO-1', totalWeightKg: 100 },
      notes: 'gọi trước',
      requiredVehicleTypeId: 'vt1',
      points: [
        {
          seq: 1,
          type: 'PICKUP',
          addressText: 'Kho A',
          windowFrom: '2026-12-01T01:00:00Z',
          windowTo: '2026-12-01T03:00:00Z',
        },
      ],
      items: [{ seq: 1, name: 'Gạo', unit: 'bao', quantity: 10 }],
    });
    expect(copy).toMatchObject({
      customerId: 'c1',
      contractId: 'k1',
      requiredVehicleTypeId: 'vt1',
      totalWeightKg: 100,
      customerRef: '',
      notes: '',
      points: [{ addressText: 'Kho A', windowFrom: '', windowTo: '' }],
      items: [{ name: 'Gạo', quantity: 10 }],
    });
  });
});
