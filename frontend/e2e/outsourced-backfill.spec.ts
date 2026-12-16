import { expect, test } from '@playwright/test';

/**
 * Luồng 8 (tab 9), phần chuyến thuê ngoài và nhập bù (DSP-05, DSP-06, BR-18). Cần stack cục bộ có RustFS và dữ liệu
 * `ops/seed/seed.sql` (tài khoản điều phối, vì chỉ vai trò này có `trip.backfill`), cộng một nhà xe tạo ở màn "Nhà xe thuê ngoài".
 */
const PHOTO = Buffer.from([0xff, 0xd8, 0xff, 0xe0, 1, 2, 3, 4]);

test('lập chuyến thuê ngoài, gửi đi rồi nhập bù một mốc', async ({ page }) => {
  await page.goto('/login');
  await page
    .getByPlaceholder('0901234567 hoặc +84901234567')
    .fill(process.env['E2E_DISPATCHER_PHONE'] ?? '+84900000002');
  await page
    .getByPlaceholder('Nhập mật khẩu')
    .fill(process.env['E2E_DISPATCHER_PASSWORD'] ?? 'AnLog!2026#Demo');
  await page.getByRole('button', { name: 'Đăng nhập' }).click();
  await expect(page.getByText('Tổng quan quản trị')).toBeVisible();

  await page.getByRole('menuitem', { name: 'Điều phối' }).click();
  await page.getByText('Xe thuê ngoài', { exact: true }).click();
  await page.getByLabel('Nhà xe').click();
  await page.locator('.ant-select-item-option').first().click();
  await page.getByLabel('Biển số').fill('51C-999.99');
  await page.getByLabel('Tên tài xế').fill('Bác Năm');
  await page.getByRole('checkbox').nth(1).check();
  await page.getByRole('button', { name: 'Tạo chuyến' }).click();

  await page.getByRole('button', { name: 'Gửi (xe thuê ngoài đi)' }).click();
  await page.getByRole('button', { name: 'Nhập bù' }).click();
  const dialog = page.getByRole('dialog', { name: 'Nhập bù thay tài xế' });
  const now = new Date(Date.now() + 7 * 3_600_000 - 60_000).toISOString().slice(0, 16);
  await dialog.getByLabel('Giờ tới điểm').first().fill(now);
  await dialog
    .getByLabel('Ảnh chứng từ (bắt buộc)')
    .setInputFiles({ name: 'bien-ban.jpg', mimeType: 'image/jpeg', buffer: PHOTO });
  await dialog.getByRole('button', { name: 'Ghi nhập bù' }).click();

  await expect(dialog).toBeHidden();
  await expect(page.getByText('Đã tới điểm', { exact: true })).toBeVisible();
});
