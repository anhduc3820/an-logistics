import { expect, test } from '@playwright/test';
import { randomUUID } from 'node:crypto';
import {
  ADMIN_PHONE,
  DISPATCHER_PHONE,
  dispatchedTrip,
  driverPhone,
  evt,
  get,
  login,
  post,
  sendEvents,
  stopEvents,
  uploadPhoto,
  type TripView,
} from './support/api';

/**
 * Luồng 5 (tab 9; BR-16, DSP-03): điều phối huỷ điểm trong lúc tài xế mất mạng và đã làm xong điểm đó. Sự kiện tới
 * muộn được giữ lại (không mất dữ liệu) và sinh việc cần xử lý `SYNC_CONFLICT` cho điều phối.
 */
test('huỷ điểm khi tài xế mất mạng sinh việc cần xử lý, không mất sự kiện', async () => {
  const [admin, dispatcher, driver] = await Promise.all([
    login(ADMIN_PHONE),
    login(DISPATCHER_PHONE),
    login(driverPhone(2), 'DRIVER_PWA'),
  ]);
  const { tripId, orderId } = await dispatchedTrip(dispatcher, admin, '51C-900.18', driverPhone(2));
  const view = await get<TripView>(driver, `/api/v1/driver/trips/${tripId}`);
  const deviceId = randomUUID();
  const t0 = Date.now() - 120_000;

  await sendEvents(
    driver,
    [
      evt('TRIP_ACCEPTED', tripId, new Date(t0)),
      evt('TRIP_STARTED', tripId, new Date(t0 + 5000), {
        odometerKm: 1000,
        odometerPhotoKey: await uploadPhoto(driver),
      }),
    ],
    deviceId,
  );

  // Tài xế mất mạng và làm xong điểm 1; trong lúc đó điều phối huỷ đơn
  // Máy chủ đổi trạng thái (và version) của đơn ở nền sau TRIP_STARTED: đợi xong rồi mới lấy version để huỷ
  let order = await get(dispatcher, `/api/v1/orders/${orderId}`);
  await expect
    .poll(
      async () => {
        order = await get(dispatcher, `/api/v1/orders/${orderId}`);
        return order.order.status;
      },
      { timeout: 15_000 },
    )
    .toBe('PICKING_UP');
  await post(dispatcher, `/api/v1/orders/${orderId}/cancel`, {
    reasonCode: 'CUSTOMER_CANCELLED',
    version: order.order.version,
  });
  const results = await sendEvents(
    driver,
    stopEvents(tripId, view.stops[0], new Date(t0 + 20_000)),
    deviceId,
  );
  expect(results, 'ít nhất một sự kiện bị xung đột').toContain('CONFLICT');

  await expect
    .poll(
      async () =>
        (await get(dispatcher, '/api/v1/work-items?size=200')).items.some(
          (w: { type: string; tripId: string | null }) =>
            w.type === 'SYNC_CONFLICT' && w.tripId === tripId,
        ),
      { timeout: 15_000 },
    )
    .toBe(true);
});
