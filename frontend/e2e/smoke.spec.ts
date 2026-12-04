import { expect, test } from '@playwright/test';

/** Luồng khói P06-T06: đăng nhập bằng tài khoản demo → mở danh sách khách hàng. */
test('đăng nhập và mở danh sách khách hàng', async ({ page }) => {
  const phone = process.env['E2E_ADMIN_PHONE'] ?? '+84900000001';
  const password = process.env['E2E_ADMIN_PASSWORD'] ?? 'AnLog!2026#Demo';

  await page.goto('/login');
  await page.getByPlaceholder('0901234567 hoặc +84901234567').fill(phone);
  await page.getByPlaceholder('Nhập mật khẩu').fill(password);
  await page.getByRole('button', { name: 'Đăng nhập' }).click();

  await expect(page.getByText('Tổng quan quản trị')).toBeVisible();
  await page.getByRole('menuitem', { name: 'Khách hàng' }).click();
  await expect(page).toHaveURL(/\/customers/);
  await expect(
    page.getByRole('heading', { name: 'Khách hàng' }).or(page.getByText('Khách hàng').first()),
  ).toBeVisible();
});
