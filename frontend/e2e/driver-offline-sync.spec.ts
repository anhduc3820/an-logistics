import { expect, test } from '@playwright/test';
import { randomUUID } from 'node:crypto';
import {
  DISPATCHER_PHONE,
  ADMIN_PHONE,
  dispatchedTrip,
  driverPhone,
  evt,
  get,
  login,
  sendEvents,
  stopEvents,
  uploadPhoto,
  type TripView,
} from './support/api';

/**
 * Luồng 4 (tab 9; DRV-09): như luồng 3 nhưng mất mạng từ điểm 2 đến hết chuyến, sau đó có mạng lại. Hàng chờ của
 * app tài xế gửi dồn theo `deviceTime`; máy chủ nhận hết, không mất sự kiện nào và gửi lại không làm trùng.
 */
test('mất mạng từ điểm 2 đến hết chuyến rồi đồng bộ lại', async () => {
  const [admin, dispatcher, driver] = await Promise.all([
    login(ADMIN_PHONE),
    login(DISPATCHER_PHONE),
    login(driverPhone(1), 'DRIVER_PWA'),
  ]);
  const { tripId } = await dispatchedTrip(dispatcher, admin, '51C-900.13', driverPhone(1));
  const view = await get<TripView>(driver, `/api/v1/driver/trips/${tripId}`);
  const deviceId = randomUUID();
  const t0 = Date.now() - 120_000;
  const at = (s: number) => new Date(t0 + s * 1000);

  // Còn mạng: nhận chuyến, bắt đầu, làm xong điểm 1
  const online = [
    evt('TRIP_ACCEPTED', tripId, at(0)),
    evt('TRIP_STARTED', tripId, at(5), {
      odometerKm: 1000,
      odometerPhotoKey: await uploadPhoto(driver),
    }),
    ...stopEvents(tripId, view.stops[0], at(10)),
  ];
  expect((await sendEvents(driver, online, deviceId)).every((r) => r.startsWith('APPLIED'))).toBe(
    true,
  );

  // Mất mạng: điểm 2 và kết thúc chuyến nằm trong hàng chờ, gửi dồn một lô khi có mạng lại
  const queued = [
    ...stopEvents(tripId, view.stops[1], at(40)),
    evt('TRIP_COMPLETED', tripId, at(70), {
      odometerKm: 1040,
      odometerPhotoKey: await uploadPhoto(driver),
    }),
  ];
  const results = await sendEvents(driver, queued, deviceId);
  expect(
    results.every((r) => r.startsWith('APPLIED')),
    JSON.stringify(results),
  ).toBe(true);

  // Gửi lại lô (mạng chập chờn) không tạo sự kiện trùng
  expect((await sendEvents(driver, queued, deviceId)).every((r) => r === 'DUPLICATE')).toBe(true);
  expect((await get(dispatcher, `/api/v1/trips/${tripId}`)).status).toBe('COMPLETED');
});
