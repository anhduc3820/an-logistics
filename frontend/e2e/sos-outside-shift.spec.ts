import { expect, test } from '@playwright/test';
import { randomUUID } from 'node:crypto';
import { DISPATCHER_PHONE, driverPhone, get, login, post } from './support/api';

/** TC-014-E1 (DRV-08; Đ-60 DEC-03, Đ-66): tài xế bấm SOS khi chưa bắt đầu ca, văn phòng thấy việc và biết gọi ai. */
test('SOS trước khi bắt đầu ca vẫn tới văn phòng kèm số điện thoại tài xế', async () => {
  const phone = driverPhone(12);
  const [dispatcher, driver] = await Promise.all([
    login(DISPATCHER_PHONE),
    login(phone, 'DRIVER_PWA'),
  ]);

  const res = await post(driver, '/api/v1/driver/events:batch', {
    deviceId: randomUUID(),
    events: [
      {
        eventId: randomUUID(),
        type: 'SOS_RAISED',
        deviceTime: new Date().toISOString(),
        payload: {},
      },
    ],
  });
  expect(res.results[0].result).toBe('APPLIED_WITH_FLAGS');
  expect(res.results[0].flags).toContain('outside_shift');

  await expect
    .poll(async () =>
      (await get(dispatcher, '/api/v1/work-items?size=200')).items.some(
        (item: { type: string; severity: string; driverPhone?: string }) =>
          item.type === 'SOS' && item.severity === 'CRITICAL' && item.driverPhone === phone,
      ),
    )
    .toBe(true);
});
