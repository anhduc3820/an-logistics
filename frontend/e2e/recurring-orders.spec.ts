import { expect, type Page, test } from '@playwright/test';

/**
 * ORD-06 (P21): tạo mẫu đơn định kỳ, xem trước các ngày sắp sinh, tạm dừng và chạy lại.
 * Việc nền sinh đơn chạy mỗi giờ nên không chờ trong luồng này; việc sinh đúng một đơn (BR-31, BR-32) có
 * `GenerateRecurringOrdersIT` trên PostGIS thật.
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

test('tạo mẫu định kỳ, xem trước ngày sắp sinh đơn, tạm dừng rồi chạy lại', async ({ page }) => {
  const name = `Tuyến E2E ${Date.now()}`;
  await login(page);

  await page.getByRole('menuitem', { name: 'Đơn định kỳ' }).click();
  await page.getByRole('button', { name: 'Tạo mẫu định kỳ' }).click();

  await page.getByLabel('Tên mẫu (tuyến)').fill(name);
  await page.getByLabel('Khách hàng').click();
  await page.locator('.ant-select-item-option').first().click();
  await page
    .getByTestId('point-0')
    .getByLabel('Địa chỉ', { exact: true })
    .fill('Kho Long Hậu, Long An');
  await page
    .getByTestId('point-1')
    .getByLabel('Địa chỉ', { exact: true })
    .fill('Đại lý A, TP. Hồ Chí Minh');
  await page.getByRole('button', { name: 'Lưu mẫu' }).click();

  const row = page.getByRole('row', { name }).first();
  await expect(row).toBeVisible();
  await expect(row.getByText('Đang chạy')).toBeVisible();

  // màn sửa có phần xem trước các ngày sắp sinh đơn
  await row.getByRole('link', { name }).click();
  await expect(page.getByText('Các ngày sắp sinh đơn')).toBeVisible();
  await expect(page.getByText('Chờ sinh').first()).toBeVisible();

  await page.getByRole('menuitem', { name: 'Đơn định kỳ' }).click();
  const listed = page.getByRole('row', { name }).first();
  await listed.getByRole('button', { name: 'Tạm dừng' }).click();
  await expect(listed.getByText('Tạm dừng', { exact: true }).first()).toBeVisible();
  await listed.getByRole('button', { name: 'Chạy lại' }).click();
  await expect(listed.getByText('Đang chạy')).toBeVisible();
});

test('lưu đơn thành mẫu định kỳ giữ điểm lấy và giao của đơn', async ({ page }) => {
  const reference = `REC-${Date.now()}`;
  await login(page);

  await page.getByRole('menuitem', { name: 'Đơn hàng' }).click();
  await page.getByRole('button', { name: 'Tạo đơn', exact: true }).click();
  await page.getByLabel('Khách hàng').click();
  await page.locator('.ant-select-item-option').first().click();
  await page.getByLabel('Mã tham chiếu của khách').fill(reference);
  await page.getByTestId('point-0').getByLabel('Địa chỉ', { exact: true }).fill('Kho Biên Hoà');
  await page
    .getByTestId('point-1')
    .getByLabel('Địa chỉ', { exact: true })
    .fill('Đại lý B, Bình Dương');
  await page.getByRole('button', { name: 'Lưu đơn' }).click();
  await expect(page.getByText('Chưa xếp chuyến').first()).toBeVisible();

  await page.getByRole('button', { name: 'Lưu đơn này thành định kỳ' }).click();
  await expect(page.getByLabel('Tên mẫu (tuyến)')).toHaveValue(reference);
  await expect(page.getByTestId('point-0').getByLabel('Địa chỉ', { exact: true })).toHaveValue(
    'Kho Biên Hoà',
  );
  await expect(page.getByTestId('point-1').getByLabel('Địa chỉ', { exact: true })).toHaveValue(
    'Đại lý B, Bình Dương',
  );
});
