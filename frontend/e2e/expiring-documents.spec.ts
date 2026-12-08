import { expect, type Page, test } from '@playwright/test';

/**
 * Luồng 10 (tab 9), phần trên màn hình. Cần dữ liệu `ops/seed/seed.sql`: xe 51C-900.05 hết hạn đăng
 * kiểm, xe 51C-900.10 sắp hết hạn. Phần "xe biến khỏi danh sách đủ điều kiện" và "có thông báo" do
 * kiểm thử tích hợp `DocumentReminderIT.BR21_expiredVehicleInspectionRemovesVehicleAndNotifies` kiểm
 * (thông báo do việc chạy nền 06:00 sinh ra).
 */
async function login(page: Page) {
  await page.goto('/login');
  await page
    .getByPlaceholder('0901234567 hoặc +84901234567')
    .fill(process.env['E2E_ADMIN_PHONE'] ?? '+84900000001');
  await page
    .getByPlaceholder('Nhập mật khẩu')
    .fill(process.env['E2E_ADMIN_PASSWORD'] ?? 'AnLog!2026#Demo');
  await page.getByRole('button', { name: 'Đăng nhập' }).click();
  await expect(page.getByText('Tổng quan quản trị')).toBeVisible();
}

test('giấy tờ hết hạn và sắp hết hạn hiện trong danh sách', async ({ page }) => {
  await login(page);
  await page.getByRole('menuitem', { name: 'Giấy tờ sắp hết hạn' }).click();

  await expect(page.getByRole('row', { name: /51C-900\.05/ })).toContainText('Đã hết hạn');
  await expect(page.getByRole('row', { name: /51C-900\.10/ })).toContainText(/Còn \d+ ngày/);
});
