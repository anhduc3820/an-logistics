import { describe, expect, it } from 'vitest';
import { driverAccountOptions } from './driverAccounts';

describe('Chọn tài khoản khi thêm tài xế (MDM-05)', () => {
  it('chỉ liệt kê tài khoản vai trò Tài xế chưa có hồ sơ', () => {
    const options = driverAccountOptions(
      [
        { id: 'u1', fullName: 'An', phone: '+84900000001', roles: ['DRIVER'] },
        { id: 'u2', fullName: 'Bình', phone: '+84900000002', roles: ['DRIVER'] },
        { id: 'u3', fullName: 'Chi', phone: '+84900000003', roles: ['DISPATCHER'] },
      ],
      [{ userId: 'u1' }],
    );

    expect(options).toEqual([{ value: 'u2', label: 'Bình · +84900000002' }]);
  });
});
