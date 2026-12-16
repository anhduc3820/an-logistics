import { type components } from '@tms/api-client';

type UserView = Pick<components['schemas']['UserView'], 'id' | 'fullName' | 'phone' | 'roles'>;
type DriverRef = Pick<components['schemas']['DriverDto'], 'userId'>;

/** Tài khoản vai trò Tài xế chưa có hồ sơ tài xế. */
export function driverAccountOptions(users: readonly UserView[], drivers: readonly DriverRef[]) {
  const taken = new Set(drivers.map((d) => d.userId));
  return users
    .filter((u) => u.roles?.includes('DRIVER') && !taken.has(u.id))
    .map((u) => ({ value: u.id ?? '', label: `${u.fullName ?? ''} · ${u.phone ?? ''}` }));
}
