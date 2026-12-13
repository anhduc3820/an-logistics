import { expect, test } from '@playwright/test';
import { randomUUID } from 'node:crypto';
import {
  ADMIN_PHONE,
  DISPATCHER_PHONE,
  assign,
  dispatchTrip,
  dispatchedTrip,
  driverPhone,
  evt,
  get,
  login,
  pickVehicleAndDriver,
  post,
  sendEvents,
  tripVersion,
  uploadPhoto,
} from './support/api';

/**
 * Luồng 7 (tab 9; BR-26, DSP-04): xe hỏng giữa đường, chuyển các điểm còn lại sang xe khác. Chuyến cũ thành
 * `TRANSFERRED`, chuyến mới `DRAFT` mang các việc chưa làm; gán xe và tài xế mới rồi gửi đi.
 */
test('xe hỏng giữa đường, chuyển các điểm còn lại sang xe khác', async () => {
  const [admin, dispatcher, driver] = await Promise.all([
    login(ADMIN_PHONE),
    login(DISPATCHER_PHONE),
    login(driverPhone(4), 'DRIVER_PWA'),
  ]);
  const { tripId } = await dispatchedTrip(dispatcher, admin, '51C-900.28', driverPhone(4));
  const t0 = Date.now() - 60_000;
  const results = await sendEvents(
    driver,
    [
      evt('TRIP_ACCEPTED', tripId, new Date(t0)),
      evt('TRIP_STARTED', tripId, new Date(t0 + 5000), {
        odometerKm: 1000,
        odometerPhotoKey: await uploadPhoto(driver),
      }),
    ],
    randomUUID(),
  );
  expect(results.every((r) => r.startsWith('APPLIED'))).toBe(true);

  // Xe hỏng: chuyển các điểm chưa làm sang chuyến mới
  const transferred = await post(dispatcher, `/api/v1/trips/${tripId}/transfer`, {
    version: await tripVersion(dispatcher, tripId),
    reasonCode: 'BREAKDOWN',
    reasonNote: 'Nổ lốp giữa đường',
  });
  expect(transferred.oldTrip.status).toBe('TRANSFERRED');
  expect(transferred.newTrip.status).toBe('DRAFT');
  const newTripId = transferred.newTrip.id as string;

  // Gán xe và tài xế khác rồi gửi chuyến mới
  const { vehicleId, driverId } = await pickVehicleAndDriver(
    dispatcher,
    '51C-900.14',
    driverPhone(5),
  );
  await assign(dispatcher, newTripId, vehicleId, driverId);
  await dispatchTrip(dispatcher, newTripId);
  expect((await get(dispatcher, `/api/v1/trips/${newTripId}`)).status).toBe('DISPATCHED');
  expect((await get(dispatcher, `/api/v1/trips/${tripId}`)).status).toBe('TRANSFERRED');
});
