import { randomUUID } from 'node:crypto';
import { expect, type Page, test } from '@playwright/test';
import {
  ADMIN_PHONE,
  DISPATCHER_PHONE,
  dispatchedTrip,
  driverPhone,
  evt,
  get,
  login,
  sendEvents,
  stopEvents,
  type TripView,
  uploadPhoto,
} from './support/api';

/**
 * Luồng 3 đến hết các điểm (tab 9; P11-T05, DRV-03/04/05): nhận chuyến, mở giấy vận tải khi máy bay, bắt đầu
 * chuyến với km đầu và ảnh đồng hồ, làm hết các điểm với đủ bằng chứng. Kết thúc chuyến bật ở P13.
 * Camera giả của Chromium thay camera thật; chữ ký vẽ bằng chuột trên canvas.
 */
const DRIVER_URL = process.env['E2E_DRIVER_URL'] ?? 'http://localhost:5174/driver/';

test.use({
  viewport: { width: 390, height: 844 },
  permissions: ['camera'],
  launchOptions: {
    args: ['--use-fake-device-for-media-stream', '--use-fake-ui-for-media-stream'],
  },
});

/**
 * Khung camera đôi khi trống, nghi do PhotoField gán `srcObject` trong requestAnimationFrame trước khi thẻ video được
 * vẽ (chưa kiểm chứng; sửa ở ENG-206, EP-012-T01). Đóng rồi mở lại camera như tài xế sẽ làm; bỏ vòng này khi đã sửa.
 */
async function openCameraWithPicture(page: Page, label: RegExp): Promise<void> {
  const video = page.locator('video.camera-preview');
  for (let attempt = 1; attempt <= 3; attempt += 1) {
    await page.getByRole('button', { name: label }).click();
    try {
      await expect
        .poll(() => video.evaluate((v: HTMLVideoElement) => v.videoWidth), { timeout: 2_000 })
        .toBeGreaterThan(0);
      return;
    } catch {
      const hasStream = await video.evaluate((v: HTMLVideoElement) => v.srcObject !== null);
      console.log(`camera trống lần ${attempt}, srcObject ${hasStream ? 'đã gán' : 'chưa gán'}`);
      await page.getByRole('button', { name: 'Đóng camera' }).click();
    }
  }
  throw new Error('camera không có khung hình sau 3 lần mở');
}

async function takePhoto(page: Page, label: RegExp): Promise<void> {
  await openCameraWithPicture(page, label);
  const shutter = page.getByRole('button', { name: 'Chụp', exact: true });
  await shutter.click();
  await expect(shutter).toBeEnabled(); // nút bật lại khi đã nén và lưu xong ảnh
  await page.getByRole('button', { name: 'Đóng camera' }).click();
}

async function fulfilProofs(page: Page): Promise<void> {
  const submit = page.getByRole('button', { name: 'Hoàn thành', exact: true });
  const photos = /^Chụp ảnh: Ảnh hàng hoá/;
  // Mỗi vòng bổ sung một thứ còn thiếu cho tới khi nút Hoàn thành bật
  for (let guard = 0; guard < 12 && (await submit.isDisabled()); guard += 1) {
    if (await page.getByText('Thiếu ảnh hàng hoá').isVisible()) {
      await takePhoto(page, photos);
    } else if (await page.getByText('Thiếu ảnh biên bản').isVisible()) {
      await takePhoto(page, /^Chụp ảnh: Ảnh biên bản/);
    } else if (await page.getByText('Thiếu chữ ký').isVisible()) {
      const canvas = page.locator('canvas.signature-canvas');
      const box = await canvas.boundingBox();
      if (box) {
        await page.mouse.move(box.x + 20, box.y + 20);
        await page.mouse.down();
        await page.mouse.move(box.x + box.width - 20, box.y + box.height - 20, { steps: 8 });
        await page.mouse.up();
      }
    } else if (await page.getByText('Thiếu tên người nhận').isVisible()) {
      await page.getByLabel('Tên người nhận').fill('Nguyễn Văn B');
    }
  }
  await expect(submit).toBeEnabled();
  await submit.click();
}

test('bắt đầu chuyến rồi làm hết các điểm với đủ bằng chứng', async ({ page, context }) => {
  await page.goto(DRIVER_URL);
  await page
    .getByPlaceholder('0901234567 hoặc +84901234567')
    .fill(process.env['E2E_DRIVER_PHONE'] ?? '+84900000005');
  await page
    .getByPlaceholder('Nhập mật khẩu')
    .fill(process.env['E2E_DRIVER_PASSWORD'] ?? 'AnLog!2026#Demo');
  await page.getByRole('button', { name: 'Đăng nhập' }).click();

  const decline = page.getByRole('button', { name: 'Không chia sẻ vị trí, tiếp tục' });
  const trip = page.getByRole('button', { name: /CX-DEMO-0001/ });
  await expect(decline.or(trip)).toBeVisible();
  if (await decline.isVisible()) {
    await decline.click();
  }

  await trip.click();
  const accept = page.getByRole('button', { name: 'Nhận chuyến' });
  const waybill = page.getByRole('button', { name: 'Giấy vận tải' });
  await expect(accept.or(waybill)).toBeVisible();
  if (await accept.isVisible()) {
    await accept.click();
  }

  // Giấy vận tải mở được khi máy bay
  await context.setOffline(true);
  await waybill.click();
  await expect(page.getByText(/Bản số/)).toBeVisible();
  await page.getByRole('button', { name: 'Quay lại' }).click();
  await context.setOffline(false);

  // Bắt đầu chuyến: km đầu + ảnh đồng hồ (BR-14)
  await page.getByRole('button', { name: 'Bắt đầu chuyến' }).click();
  await page.getByLabel('Số km trên đồng hồ').fill('12345');
  await takePhoto(page, /^Chụp ảnh: Ảnh đồng hồ/);
  await page.getByRole('button', { name: 'Bắt đầu đi' }).click();

  // Mỗi điểm: đến → bắt đầu làm → hoàn thành các việc → rời điểm; có dẫn đường tới Google Maps (DRV-03)
  await expect(page.getByRole('link', { name: 'Dẫn đường' }).first()).toHaveAttribute(
    'href',
    /google\.com\/maps\/dir\/\?api=1&destination=/,
  );
  const big = (name: string) => page.getByRole('button', { name, exact: true });
  await expect(big('Đã tới điểm')).toBeVisible();
  for (let guard = 0; guard < 40; guard += 1) {
    if (await big('Đã tới điểm').isVisible()) {
      await big('Đã tới điểm').click();
    } else if (await big('Bắt đầu bốc/dỡ hàng').isVisible()) {
      await big('Bắt đầu bốc/dỡ hàng').click();
    } else if (await big('Hoàn thành việc').isVisible()) {
      await big('Hoàn thành việc').click();
      await fulfilProofs(page);
    } else if (await big('Rời điểm').isVisible()) {
      await big('Rời điểm').click();
    } else {
      break;
    }
    await page.waitForTimeout(150);
  }

  // Hết điểm: không còn nút mốc nào và hàng chờ gửi về 0 sau khi đồng bộ
  for (const name of ['Đã tới điểm', 'Bắt đầu bốc/dỡ hàng', 'Hoàn thành việc', 'Rời điểm']) {
    await expect(big(name)).toBeHidden();
  }
  await expect(page.getByText('Đã đồng bộ tất cả')).toBeVisible({ timeout: 30_000 });
});

/** TC-105-E1 (EP-003-T04): S3 từ chối hẳn một ảnh; điểm sau vẫn tới văn phòng, chụp lại thì việc cũ được gửi. */
test.describe('một ảnh không tải lên được', () => {
  // Service worker nhận yêu cầu trước thì page.route không thấy
  test.use({ serviceWorkers: 'block' });

  test('điểm sau vẫn được ghi nhận và chụp lại được ảnh', async ({ page }) => {
    const [admin, dispatcher, driver] = await Promise.all([
      login(ADMIN_PHONE),
      login(DISPATCHER_PHONE),
      login(driverPhone(8), 'DRIVER_PWA'),
    ]);
    const { tripId } = await dispatchedTrip(dispatcher, admin, '51C-900.24', driverPhone(8), {
      pickupMinPhotos: 1,
    });
    const view = await get<TripView>(driver, `/api/v1/driver/trips/${tripId}`);
    const t0 = Date.now() - 120_000;
    const at = (s: number) => new Date(t0 + s * 1000);
    const setup = [
      evt('TRIP_ACCEPTED', tripId, at(0)),
      evt('TRIP_STARTED', tripId, at(5), {
        odometerKm: 1000,
        odometerPhotoKey: await uploadPhoto(driver),
      }),
      ...stopEvents(tripId, view.stops[0], at(10)).slice(0, 2),
    ];
    const results = await sendEvents(driver, setup, randomUUID());
    expect(results.every((r) => r.startsWith('APPLIED'))).toBe(true);

    // S3 thật trả 403 kèm header CORS; thiếu header thì trình duyệt coi là lỗi mạng
    const photoUpload = /\/proofs\/.*[?&]X-Amz-/;
    await page.route(photoUpload, async (route) => {
      if (route.request().method() === 'PUT') {
        await route.fulfill({ status: 403, headers: { 'access-control-allow-origin': '*' } });
      } else {
        await route.continue();
      }
    });

    await page.goto(DRIVER_URL);
    await page.getByPlaceholder('0901234567 hoặc +84901234567').fill(driverPhone(8));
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

    await page.getByRole('button', { name: 'Hoàn thành việc', exact: true }).click();
    await fulfilProofs(page);
    await page.getByRole('button', { name: 'Rời điểm', exact: true }).click();
    await page.getByRole('button', { name: 'Đã tới điểm', exact: true }).click();

    const lost = page.getByRole('alert', { name: 'Ảnh không gửi được, hãy chụp lại' });
    await expect(lost).toBeVisible({ timeout: 30_000 });
    await expect
      .poll(
        async () =>
          (await get(dispatcher, `/api/v1/trips/${tripId}`)).stops.map(
            (s: { status: string }) => s.status,
          ),
        { timeout: 60_000 },
      )
      .toContain('ARRIVED');

    await page.unroute(photoUpload);
    await openCameraWithPicture(page, /^Chụp ảnh: 1\. /);
    await page.getByRole('button', { name: 'Chụp', exact: true }).click();
    await expect(lost).toBeHidden();
    await expect(page.getByText('Đã đồng bộ tất cả')).toBeVisible({ timeout: 30_000 });
  });
});
