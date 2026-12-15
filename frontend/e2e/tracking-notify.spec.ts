import { expect, request, test } from '@playwright/test';
import { randomUUID } from 'node:crypto';
import {
  ADMIN_PHONE,
  API_URL,
  DISPATCHER_PHONE,
  assign,
  createCustomer,
  createOrder,
  createTrip,
  dispatchTrip,
  driverPhone,
  evt,
  get,
  login,
  pickVehicleAndDriver,
  post,
  sendEvents,
  stopEvents,
  uploadPhoto,
  type TripView,
} from './support/api';

/**
 * PLT-07 và TRK-04 (P22): khách bật email cho "đã giao", đơn chạy xong qua REST thì có một dòng "đã gửi" ở lịch sử
 * thông báo (hộp thư giả của hồ sơ `local`, đọc qua `/outbound-messages`, không có endpoint riêng cho e2e) và trang
 * `/t/{mã}` mở được không cần đăng nhập, có ảnh giao hàng.
 */
test('đơn giao xong: email "đã giao" được ghi nhận và trang theo dõi có ảnh', async () => {
  const [admin, dispatcher, driver] = await Promise.all([
    login(ADMIN_PHONE),
    login(DISPATCHER_PHONE),
    login(driverPhone(6), 'DRIVER_PWA'),
  ]);

  // Khách bật email cho sự việc "đã giao"
  const customerId = await createCustomer(admin);
  const settings = await get(admin, `/api/v1/customers/${customerId}/notification-settings`);
  expect(settings.emailEnabled).toBe(false);
  const putRes = await admin.ctx.put(`/api/v1/customers/${customerId}/notification-settings`, {
    data: {
      emailEnabled: true,
      emails: ['khach@e2e.test'],
      events: ['DELIVERED'],
      version: settings.version,
    },
    headers: { 'X-XSRF-TOKEN': admin.xsrf, 'X-App-Version': '9.0.0' },
  });
  expect(putRes.status()).toBe(200);

  // Một đơn hai điểm chạy hết chuyến, điểm giao có một ảnh
  const orderId = await createOrder(dispatcher, customerId);
  const tripId = await createTrip(dispatcher, orderId);
  const { vehicleId, driverId } = await pickVehicleAndDriver(
    dispatcher,
    '51C-900.13',
    driverPhone(6),
  );
  await assign(dispatcher, tripId, vehicleId, driverId);
  await dispatchTrip(dispatcher, tripId);

  // Điều phối lấy đường dẫn theo dõi (idempotent) trước khi đơn kết thúc
  const link = await post(dispatcher, `/api/v1/tracking-links?orderId=${orderId}`);
  const code = new URL(link.url as string).pathname.split('/').pop();
  expect(code).toHaveLength(22);

  const view = await get<TripView>(driver, `/api/v1/driver/trips/${tripId}`);
  const deviceId = randomUUID();
  const t0 = Date.now() - 120_000;
  const at = (s: number) => new Date(t0 + s * 1000);
  const photoKey = await uploadPhoto(driver);
  const deliveryStop = stopEvents(tripId, view.stops[1], at(40)).map((e) =>
    e.type === 'TASK_COMPLETED' ? { ...e, payload: { photoKeys: [photoKey] } } : e,
  );
  const events = [
    evt('TRIP_ACCEPTED', tripId, at(0)),
    evt('TRIP_STARTED', tripId, at(5), {
      odometerKm: 1000,
      odometerPhotoKey: await uploadPhoto(driver),
    }),
    ...stopEvents(tripId, view.stops[0], at(10)),
    ...deliveryStop,
    evt('TRIP_COMPLETED', tripId, at(70), {
      odometerKm: 1040,
      odometerPhotoKey: await uploadPhoto(driver),
    }),
  ];
  const results = await sendEvents(driver, events, deviceId);
  expect(
    results.every((r) => r.startsWith('APPLIED')),
    JSON.stringify(results),
  ).toBe(true);

  // Tin gửi bất đồng bộ sau khi giao dịch xong: chờ tới khi thấy dòng "đã gửi", địa chỉ đã che
  await expect
    .poll(
      async () => {
        const rows = await get<{ status: string; recipient: string }[]>(
          dispatcher,
          `/api/v1/outbound-messages?orderId=${orderId}`,
        );
        return rows.map((r) => `${r.status} ${r.recipient}`);
      },
      { timeout: 30_000 },
    )
    .toEqual(['SENT k***@e2e.test']);

  // Trang công khai: không đăng nhập, có mã đơn và liên kết ảnh
  const anonymous = await request.newContext({ baseURL: API_URL });
  const page = await anonymous.get(`/t/${code}`);
  expect(page.status()).toBe(200);
  expect(page.headers()['cache-control']).toContain('no-store');
  const html = await page.text();
  expect(html).toContain('Ảnh 1');
  expect((await anonymous.get(`/t/${code}/photos/1`, { maxRedirects: 0 })).status()).toBe(302);
  expect((await anonymous.get(`/t/${'x'.repeat(22)}`)).status()).toBe(404);
});
