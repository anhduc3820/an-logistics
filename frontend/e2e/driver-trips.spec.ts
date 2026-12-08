import { expect, test } from '@playwright/test';

/**
 * Tài xế nhận chuyến demo của `ops/seed` rồi mở giấy vận tải khi mất sóng (tab 9, luồng 3; Đ-18).
 * Chạy trên app tài xế đã build (vite preview), cùng nguồn với API.
 */
const DRIVER_URL = process.env['E2E_DRIVER_URL'] ?? 'http://localhost:5174/driver/';

test.use({ viewport: { width: 390, height: 844 } });

test('nhận chuyến, mở giấy vận tải khi offline', async ({ page, context }) => {
  await page.goto(DRIVER_URL);
  await page
    .getByPlaceholder('0901234567 hoặc +84901234567')
    .fill(process.env['E2E_DRIVER_PHONE'] ?? '+84900000005');
  await page
    .getByPlaceholder('Nhập mật khẩu')
    .fill(process.env['E2E_DRIVER_PASSWORD'] ?? 'AnLog!2026#Demo');
  await page.getByRole('button', { name: 'Đăng nhập' }).click();

  // Màn đồng ý vị trí chỉ hiện ở lần đầu
  const decline = page.getByRole('button', { name: 'Không chia sẻ vị trí, tiếp tục' });
  const trip = page.getByRole('button', { name: /CX-DEMO-0001/ });
  await expect(decline.or(trip)).toBeVisible();
  if (await decline.isVisible()) {
    await decline.click();
  }

  await trip.click();
  const accept = page.getByRole('button', { name: 'Nhận chuyến' });
  // isVisible() không chờ: đợi màn chi tiết đọc xong dữ liệu trên máy
  await expect(accept.or(page.getByRole('button', { name: 'Giấy vận tải' }))).toBeVisible();
  if (await accept.isVisible()) {
    await accept.click();
  }

  await context.setOffline(true);
  await page.getByRole('button', { name: 'Giấy vận tải' }).click();
  await expect(page.getByText(/Bản số/)).toBeVisible();
  await expect(page.getByText('51C-900.03')).toBeVisible();
});
