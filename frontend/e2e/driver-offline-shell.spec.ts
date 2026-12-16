import { expect, test } from '@playwright/test';

const DRIVER_URL = process.env['E2E_DRIVER_URL'] ?? 'http://localhost:5174/driver/';

/** DRV-01, offline-first: tải lại khi mất sóng vẫn mở được app từ service worker (chỉ có ở bản build). */
test('tải lại khi mất mạng vẫn mở được app tài xế', async ({ page, context }) => {
  await page.goto(DRIVER_URL);
  await page.evaluate(async () => {
    await navigator.serviceWorker.ready;
  });

  await context.setOffline(true);
  await page.reload();

  await expect(page.getByRole('heading', { name: 'TMS Tài xế' })).toBeVisible();
});
