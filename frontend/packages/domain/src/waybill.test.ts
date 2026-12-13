import { describe, expect, it } from 'vitest';
import { buildWaybill, type WaybillTrip } from './waybill.js';

const task = { orderId: 'o1', status: 'PENDING' };
const trip: WaybillTrip = {
  code: 'CH-1',
  waybillVersion: 3,
  plannedStartAt: '2026-12-09T00:00:00Z',
  plannedEndAt: null,
  operator: { name: 'Công ty Mẫu', transportLicenseNo: 'GP-1', addressText: null, phone: null },
  vehiclePlate: '51C-000.01',
  trailerPlate: null,
  driverName: 'Tài xế Thử',
  orders: [
    {
      id: 'o1',
      code: 'DH-1',
      customerName: 'Khách A',
      contractCode: 'HD-9',
      cargoDescription: 'Gạo',
      totalWeightKg: 8450.5,
      totalVolumeM3: null,
      totalPackages: null,
    },
    {
      id: 'o2',
      code: 'DH-2',
      customerName: 'Khách B',
      contractCode: null,
      cargoDescription: null,
      totalWeightKg: null,
      totalVolumeM3: null,
      totalPackages: null,
    },
  ],
  stops: [
    { seq: 2, addressText: 'Điểm cuối', status: 'PENDING', tasks: [task] },
    { seq: 1, addressText: 'Điểm đầu', status: 'PENDING', tasks: [task] },
    {
      seq: 3,
      addressText: 'Điểm đã huỷ',
      status: 'CANCELLED',
      tasks: [{ orderId: 'o2', status: 'CANCELLED' }],
    },
  ],
};

describe('Giấy vận tải trên app (Đ-18)', () => {
  const waybill = buildWaybill(trip);
  const text = JSON.stringify(waybill);

  it('có phiên bản và các trường dự kiến của chuyến', () => {
    expect(waybill.version).toBe(3);
    expect(waybill.rows.map((r) => r.value)).toEqual(
      expect.arrayContaining(['Công ty Mẫu', 'GP-1', '51C-000.01', 'Tài xế Thử']),
    );
    expect(text).toContain('09/12/2026 07:00');
  });

  it('hành trình theo thứ tự điểm, bỏ điểm đã huỷ', () => {
    expect(waybill.route).toEqual(['Điểm đầu', 'Điểm cuối']);
  });

  it('mỗi đơn còn hàng trên chuyến: người thuê, hợp đồng, hàng và khối lượng', () => {
    expect(waybill.orders.map((o) => o.code)).toEqual(['DH-1']);
    expect(waybill.orders[0]?.rows.map((r) => r.value)).toEqual(
      expect.arrayContaining(['Khách A', 'HD-9', 'Gạo', '8.450,5 kg']),
    );
  });

  it('mọi trường trong waybill-fields.json đều có cách đọc', () => {
    const full = buildWaybill({
      ...trip,
      plannedEndAt: '2026-12-09T08:00:00Z',
      operator: { name: 'a', transportLicenseNo: 'b', addressText: 'c', phone: 'd' },
      trailerPlate: 'e',
      orders: [
        {
          id: 'o1',
          code: 'DH-1',
          customerName: 'k',
          contractCode: 'h',
          cargoDescription: 'g',
          totalWeightKg: 1,
          totalVolumeM3: 1,
          totalPackages: 1,
        },
      ],
    });

    const values = [...full.rows, ...(full.orders[0]?.rows ?? [])].map((r) => r.value);
    expect(values).toHaveLength(16);
    expect(values).not.toContain('—');
  });
});
