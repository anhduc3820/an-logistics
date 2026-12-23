import { expect, type Page, test } from '@playwright/test';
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

/**
 * TC-009-E1 (EP-003-T02): app thật, máy chủ từ chối một sự kiện; việc ở điểm sau vẫn tới văn phòng.
 * TC-103-E1 (EP-004-T03): sự kiện bị từ chối được chuyển cho văn phòng, tài xế đăng xuất được.
 * TC-104-E1 (EP-004-T04): điều phối nhập bù đúng sự kiện đó, điểm 1 hoàn tất và việc cần xử lý đóng.
 */
test.describe('một sự kiện bị từ chối không chặn điểm sau', () => {
  // Service worker nhận yêu cầu trước thì page.route không thấy
  test.use({ viewport: { width: 390, height: 844 }, serviceWorkers: 'block' });

  test('sự kiện rời điểm 1 bị từ chối, điểm 2 vẫn được ghi nhận', async ({ page }) => {
    test.setTimeout(120_000);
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
    await expect(page.getByText('Đã chuyển 1 mục cho văn phòng kiểm tra.')).toBeVisible();

    await page.getByRole('button', { name: 'Ca của tôi' }).click();
    await page.getByRole('button', { name: 'Đăng xuất' }).click();
    await expect(page.getByPlaceholder('Nhập mật khẩu')).toBeVisible();
    const handedOver = async () => {
      const { items } = await get<{
        items: { tripId?: string; sourceRefType?: string; sourceRefId?: string }[];
      }>(dispatcher, '/api/v1/work-items?size=200');
      return items.filter((i) => i.sourceRefType === 'UndeliveredEvent' && i.tripId === tripId);
    };
    await expect.poll(async () => (await handedOver()).length, { timeout: 30_000 }).toBe(1);

    await page.unrouteAll({ behavior: 'ignoreErrors' });
    await page.setViewportSize({ width: 1280, height: 900 });
    await page.goto('/login');
    await page.getByPlaceholder('0901234567 hoặc +84901234567').fill(DISPATCHER_PHONE);
    await page
      .getByPlaceholder('Nhập mật khẩu')
      .fill(process.env['E2E_PASSWORD'] ?? 'AnLog!2026#Demo');
    await page.getByRole('button', { name: 'Đăng nhập' }).click();
    await page.getByRole('menuitem', { name: 'Điều phối' }).click();
    // stack của CI chỉ có một thao tác được bàn giao
    await page.getByRole('button', { name: 'Xem thao tác' }).first().click();
    const details = page.getByRole('dialog', {
      name: 'Thao tác của tài xế chưa vào được hệ thống',
    });
    await expect(details.getByText('Rời điểm', { exact: true })).toBeVisible();
    await details.getByRole('button', { name: 'Nhập bù' }).click();

    const form = page.getByRole('dialog', { name: 'Nhập bù thay tài xế' });
    await form.getByLabel('Lý do nhập bù').click();
    await page.getByTitle('Lỗi ứng dụng tài xế').click();
    await form.getByLabel('Ghi chú').fill('Nhập thay từ việc cần xử lý');
    await form.getByLabel('Ảnh chứng từ (bắt buộc)').setInputFiles({
      name: 'bien-ban.jpg',
      mimeType: 'image/jpeg',
      buffer: Buffer.from([0xff, 0xd8, 0xff, 0xe0, 1, 2, 3, 4]),
    });
    await form.getByRole('button', { name: 'Ghi nhập bù' }).click();
    await expect(form).toBeHidden();

    await expect.poll(async () => (await handedOver()).length, { timeout: 30_000 }).toBe(0);
    expect((await get(dispatcher, `/api/v1/trips/${tripId}`)).stops[0].status).toBe('DONE');
  });
});

async function signIn(page: Page, phone: string): Promise<void> {
  await page.getByPlaceholder('0901234567 hoặc +84901234567').fill(phone);
  await page
    .getByPlaceholder('Nhập mật khẩu')
    .fill(process.env['E2E_PASSWORD'] ?? 'AnLog!2026#Demo');
  await page.getByRole('button', { name: 'Đăng nhập' }).click();
  const decline = page.getByRole('button', { name: 'Không chia sẻ vị trí, tiếp tục' });
  const home = page.getByRole('button', { name: 'Ca của tôi' });
  await expect(decline.or(home).first()).toBeVisible();
  if (await decline.isVisible()) {
    await decline.click();
  }
  await expect(home).toBeVisible();
}

/** TC-101-E1 (EP-004-T01): hai tài xế dùng chung máy; việc của người trước không đi dưới tên người sau. */
test.describe('hai tài xế trên một máy', () => {
  test.use({ viewport: { width: 390, height: 844 }, serviceWorkers: 'block' });

  test('việc chưa gửi của người trước chờ đúng người đó đăng nhập lại', async ({ page }) => {
    const [admin, dispatcher] = await Promise.all([login(ADMIN_PHONE), login(DISPATCHER_PHONE)]);
    const { tripId } = await dispatchedTrip(dispatcher, admin, '51C-900.29', driverPhone(9));
    const trip = await get(dispatcher, `/api/v1/trips/${tripId}`);

    let blocked = true;
    const tripsInBatches: (string | null | undefined)[] = [];
    await page.route('**/api/v1/driver/events:batch', async (route) => {
      if (blocked) {
        await route.abort();
        return;
      }
      const body = route.request().postDataJSON() as { events: { tripId?: string | null }[] };
      tripsInBatches.push(...body.events.map((e) => e.tripId));
      await route.continue();
    });

    await page.goto(DRIVER_URL);
    await signIn(page, driverPhone(9));
    await page.getByRole('button', { name: new RegExp(trip.code as string) }).click();
    const accept = page.getByRole('button', { name: 'Nhận chuyến' });
    await accept.click();
    // Mở xem chuyến cũng tạo một mục chờ gửi, nên phải đợi nút mất: việc nhận chuyến đã ghi vào máy rồi mới tải lại
    await expect(accept).toBeHidden();
    await expect(page.getByText(/Còn \d+ mục chờ gửi/)).toBeVisible();

    // Hết phiên khi còn việc chờ gửi, đồng nghiệp đăng nhập trên cùng máy
    await page.context().clearCookies();
    await page.reload();
    blocked = false;
    await signIn(page, driverPhone(10));
    await expect(page.getByText(/Máy này còn \d+ mục của tài xế khác/)).toBeVisible();
    await page.getByRole('button', { name: 'Đồng bộ ngay' }).click();
    await expect(page.getByText('Đã đồng bộ tất cả')).toBeVisible();
    expect(tripsInBatches).not.toContain(tripId);
    await page.getByRole('button', { name: 'Ca của tôi' }).click();
    await page.getByRole('button', { name: 'Đăng xuất' }).click();

    await signIn(page, driverPhone(9));
    await expect
      .poll(async () => (await get(dispatcher, `/api/v1/trips/${tripId}`)).status, {
        timeout: 60_000,
      })
      .toBe('ACCEPTED');
    expect(tripsInBatches).toContain(tripId);
  });
});
