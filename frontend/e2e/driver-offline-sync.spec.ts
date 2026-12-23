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

const DRIVER_URL = process.env['E2E_DRIVER_URL'] ?? 'http://localhost:5174/driver/';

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

/** TC-009-E1 (EP-003-T02): app thật, máy chủ từ chối một sự kiện; việc ở điểm sau vẫn tới văn phòng. */
test.describe('một sự kiện bị từ chối không chặn điểm sau', () => {
  // Service worker nhận yêu cầu trước thì page.route không thấy
  test.use({ viewport: { width: 390, height: 844 }, serviceWorkers: 'block' });

  test('sự kiện rời điểm 1 bị từ chối, điểm 2 vẫn được ghi nhận', async ({ page }) => {
    const [admin, dispatcher, driver] = await Promise.all([
      login(ADMIN_PHONE),
      login(DISPATCHER_PHONE),
      login(driverPhone(7), 'DRIVER_PWA'),
    ]);
    const { tripId } = await dispatchedTrip(dispatcher, admin, '51C-900.19', driverPhone(7));
    const view = await get<TripView>(driver, `/api/v1/driver/trips/${tripId}`);
    const t0 = Date.now() - 120_000;
    const at = (s: number) => new Date(t0 + s * 1000);
    const setup = [
      evt('TRIP_ACCEPTED', tripId, at(0)),
      evt('TRIP_STARTED', tripId, at(5), {
        odometerKm: 1000,
        odometerPhotoKey: await uploadPhoto(driver),
      }),
      ...stopEvents(tripId, view.stops[0], at(10)).filter((e) => e.type !== 'STOP_DEPARTED'),
    ];
    const results = await sendEvents(driver, setup, randomUUID());
    expect(results.every((r) => r.startsWith('APPLIED'))).toBe(true);

    await page.route('**/api/v1/driver/events:batch', async (route) => {
      const body = route.request().postDataJSON() as { events: { type: string }[] };
      if (body.events.some((e) => e.type === 'STOP_DEPARTED')) {
        await route.fulfill({
          status: 422,
          contentType: 'application/problem+json',
          body: JSON.stringify({ status: 422, code: 'VALIDATION_FAILED' }),
        });
      } else {
        await route.continue();
      }
    });

    await page.goto(DRIVER_URL);
    await page.getByPlaceholder('0901234567 hoặc +84901234567').fill(driverPhone(7));
    await page
      .getByPlaceholder('Nhập mật khẩu')
      .fill(process.env['E2E_PASSWORD'] ?? 'AnLog!2026#Demo');
    await page.getByRole('button', { name: 'Đăng nhập' }).click();

    const code = (await get(dispatcher, `/api/v1/trips/${tripId}`)).code as string;
    const decline = page.getByRole('button', { name: 'Không chia sẻ vị trí, tiếp tục' });
    const trip = page.getByRole('button', { name: new RegExp(code) });
    await expect(decline.or(trip)).toBeVisible();
    if (await decline.isVisible()) {
      await decline.click();
    }
    await trip.click();
    await page.getByRole('button', { name: 'Rời điểm' }).click();
    await page.getByRole('button', { name: 'Đã tới điểm' }).click();

    await expect
      .poll(
        async () =>
          (await get(dispatcher, `/api/v1/trips/${tripId}`)).stops.map(
            (s: { status: string }) => s.status,
          ),
        { timeout: 60_000 },
      )
      .toContain('ARRIVED');
    await expect(page.getByText(/Có 1 mục chưa gửi được/)).toBeVisible();
    await expect(page.getByText('Đã đồng bộ tất cả')).toHaveCount(0);
  });
});
