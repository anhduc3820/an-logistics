import { describe, expect, it, vi } from 'vitest';

vi.mock('../../lib/api', () => ({ api: {} }));

import { toVehicleBody, toVehicleFormValues } from './VehiclesPage';

const row = {
  plate: '51C-1',
  vehicleTypeId: 'vt1',
  ownership: 'OWNED',
  defaultDriverId: 'd1',
};

describe('biểu mẫu xe (DSP-02)', () => {
  it('sửa xe giữ nguyên tài xế mặc định', () => {
    expect(toVehicleBody(toVehicleFormValues(row))).toMatchObject({ defaultDriverId: 'd1' });
  });

  it('bỏ trống tài xế mặc định thì không gửi', () => {
    const values = { ...toVehicleFormValues(row), defaultDriverId: undefined };
    expect(toVehicleBody(values)).not.toHaveProperty('defaultDriverId');
  });
});
