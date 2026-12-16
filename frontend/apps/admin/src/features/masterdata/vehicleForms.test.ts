import { describe, expect, it } from 'vitest';
import { toVehicleFormValues, vehicleFormSchema } from '../fleet/VehiclesPage';
import { toVehicleTypeFormValues, vehicleTypeFormSchema } from './VehicleTypesPage';

// API trả null (không bỏ trường) cho giá trị để trống
const NULLS = { payloadKg: null, grossWeightKg: null } as unknown as object;

describe('Form sửa xe với dữ liệu để trống (MDM-05)', () => {
  it('xe có tải trọng và tài xế mặc định null vẫn lưu được', () => {
    const values = toVehicleFormValues({
      plate: '51C-000.01',
      vehicleTypeId: 'type-1',
      ownership: 'OWNED',
      ...NULLS,
      ...({ defaultDriverId: null } as unknown as object),
    });

    expect(vehicleFormSchema.safeParse(values).error).toBeUndefined();
  });

  it('loại xe đầu kéo có các số đo null vẫn lưu được', () => {
    const values = toVehicleTypeFormValues({
      code: 'DAU-KEO',
      name: 'Đầu kéo',
      kind: 'TRACTOR',
      ...NULLS,
      ...({ volumeM3: null, palletCapacity: null, bodyType: null } as unknown as object),
    });

    expect(vehicleTypeFormSchema.safeParse(values).error).toBeUndefined();
  });
});
