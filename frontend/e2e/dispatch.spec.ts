import { expect, type Locator, type Page, test } from '@playwright/test';

/**
 * Luồng 2 (tab 9): lập chuyến, gán xe quá tải bị chặn, gán xe đúng thì gửi được. Cần dữ liệu
 * `ops/seed/seed.sql`: xe 51C-900.08 loại 1,5 tấn, xe 51C-900.15 loại 8 tấn.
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

/** Đơn 2.000 kg: quá tải với xe 1,5 tấn, vừa với xe 8 tấn. Trả về mã đơn. */
async function createOrder(page: Page): Promise<string> {
  await page.getByRole('menuitem', { name: 'Đơn hàng' }).click();
  await page.getByRole('button', { name: 'Tạo đơn', exact: true }).click();
  await page.getByLabel('Khách hàng').click();
  await page.locator('.ant-select-item-option').first().click();
  await page.getByLabel('Khối lượng (kg)').first().fill('2000');
  await page.getByLabel('Số kiện').fill('20');
  await page.getByTestId('point-0').getByLabel('Địa chỉ', { exact: true }).fill('Kho, Bình Dương');
  await page.getByTestId('point-1').getByLabel('Địa chỉ', { exact: true }).fill('Đại lý, Long An');
  const created = page.waitForResponse(
    (r) => r.request().method() === 'POST' && r.url().endsWith('/api/v1/orders'),
  );
  await page.getByRole('button', { name: 'Lưu đơn' }).click();
  const res = (await (await created).json()) as { order: { code: string } };
  return res.order.code;
}

/** Ngày khác nhau giữa các lần chạy để xe và tài xế không bị trùng lịch. */
function tripDay(): string {
  const offsetDays = 2 + (Math.floor(Date.now() / 1000) % 150);
  return new Date(Date.now() + offsetDays * 86_400_000).toISOString().slice(0, 10);
}

async function searchOption(dialog: Locator, selectId: string, text: string): Promise<Locator> {
  await dialog.locator(selectId).click();
  await dialog.locator(selectId).fill(text);
  return dialog.page().locator('.ant-select-item-option', { hasText: text });
}

test('lập chuyến, xe quá tải bị chặn, gán xe đúng thì gửi được', async ({ page }) => {
  await login(page);
  const code = await createOrder(page);
  const day = tripDay();

  await page.getByRole('menuitem', { name: 'Điều phối' }).click();
  await page.getByLabel('Giờ đi dự kiến').fill(`${day}T08:00`);
  await page.getByLabel('Giờ về dự kiến').fill(`${day}T12:00`);
  await page
    .getByRole('row', { name: new RegExp(code) })
    .getByRole('checkbox')
    .check();
  await page.getByRole('button', { name: 'Tạo chuyến' }).click();

  await page.getByRole('button', { name: 'Gán xe và tài xế' }).click();
  const dialog = page.getByRole('dialog', { name: 'Gán xe và tài xế' });

  const overloaded = await searchOption(dialog, '#assign-vehicle', '51C-900.08');
  await expect(overloaded).toContainText('Quá tải trọng');
  await expect(overloaded).toHaveClass(/ant-select-item-option-disabled/);
  await page.keyboard.press('Escape');

  await (await searchOption(dialog, '#assign-vehicle', '51C-900.15')).click();
  // Danh sách xe đóng hẳn rồi mới mở danh sách tài xế, kẻo bấm nhầm vào danh sách xe đang khép
  await expect(page.locator('.ant-select-dropdown:visible')).toHaveCount(0);
  await dialog.locator('#assign-driver').click();
  await page
    .locator(
      '.ant-select-dropdown:visible .ant-select-item-option:not(.ant-select-item-option-disabled)',
    )
    .first()
    .click();

  const assigned = page.waitForResponse((r) => r.url().endsWith('/assign'));
  await dialog.getByRole('button', { name: 'Xác nhận' }).click();
  if (!(await assigned).ok()) {
    await dialog.getByRole('button', { name: 'Tôi đã xem, vẫn tiếp tục' }).click();
  }
  await expect(dialog).toBeHidden();

  await page.getByRole('button', { name: 'Gửi tài xế' }).click();
  await expect(page.getByRole('button', { name: 'Thu hồi' })).toBeVisible();
});
