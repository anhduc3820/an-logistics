import { expect, type Locator, type Page, test } from '@playwright/test';
import {
  assign,
  createTrip,
  DISPATCHER_PHONE,
  dispatchTrip,
  driverPhone,
  get,
  login as apiLogin,
  pickVehicleAndDriver,
} from './support/api';

/** Luồng 1 (tab 9): tạo đơn hai điểm giao, tách đơn, tìm lại theo mã tham chiếu. */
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

async function fillPoint(point: Locator, address: string) {
  await point.getByLabel('Địa chỉ', { exact: true }).fill(address);
}

test('tạo đơn hai điểm giao, tách đơn, tìm lại theo mã tham chiếu', async ({ page }) => {
  const reference = `E2E-${Date.now()}`;
  await login(page);

  await page.getByRole('menuitem', { name: 'Đơn hàng' }).click();
  await page.getByRole('button', { name: 'Tạo đơn', exact: true }).click();

  await page.getByLabel('Khách hàng').click();
  await page.locator('.ant-select-item-option').first().click();
  await page.getByLabel('Mã tham chiếu của khách').fill(reference);
  await page.getByLabel('Khối lượng (kg)').first().fill('1000');
  await page.getByLabel('Số kiện').fill('10');
  await page.getByRole('button', { name: 'Thêm điểm' }).click();
  await fillPoint(page.getByTestId('point-0'), 'Kho tổng, Bình Dương');
  await fillPoint(page.getByTestId('point-1'), 'Đại lý 1, Đồng Nai');
  await fillPoint(page.getByTestId('point-2'), 'Đại lý 2, Long An');
  await page.getByRole('button', { name: 'Lưu đơn' }).click();

  await expect(page.getByText('Chưa xếp chuyến').first()).toBeVisible();
  await page.getByRole('button', { name: 'Tách đơn' }).click();
  const dialog = page.getByRole('dialog');
  await dialog.locator('#child-0-weightKg').fill('400');
  await dialog.locator('#child-0-packages').fill('4');
  await dialog.locator('#child-1-weightKg').fill('600');
  await dialog.locator('#child-1-packages').fill('6');
  await dialog.getByRole('button', { name: 'Xác nhận' }).click();
  await expect(page.getByText('Đơn con', { exact: true })).toBeVisible();

  await page.getByRole('menuitem', { name: 'Đơn hàng' }).click();
  const search = page.getByPlaceholder('Tìm theo mã đơn hoặc mã tham chiếu');
  await search.fill(reference);
  await search.press('Enter');
  await expect(page.getByRole('cell', { name: reference })).toHaveCount(3);

  // ORD-01: tạo đơn tương tự giữ điểm giao, bỏ mã tham chiếu
  await page.getByRole('button', { name: 'Tạo đơn tương tự' }).first().click();
  await expect(page.getByTestId('point-0').getByLabel('Địa chỉ', { exact: true })).toHaveValue(
    'Kho tổng, Bình Dương',
  );
  await expect(page.getByLabel('Mã tham chiếu của khách')).toHaveValue('');
  await page.getByRole('button', { name: 'Lưu đơn' }).click();
  await expect(page.getByText('Chưa xếp chuyến').first()).toBeVisible();
});

/** TC-209-E1 (ORD-01, ENG-209): ghim đặt trong đơn là toạ độ mà nút chỉ đường của tài xế dùng. */
test('đặt và sửa ghim cho địa chỉ lẻ, điểm dừng của tài xế mang đúng toạ độ', async ({ page }) => {
  await login(page);
  await page.getByRole('menuitem', { name: 'Đơn hàng' }).click();
  await page.getByRole('button', { name: 'Tạo đơn', exact: true }).click();
  await page.getByLabel('Khách hàng').click();
  await page.locator('.ant-select-item-option').first().click();
  await page.getByLabel('Khối lượng (kg)').first().fill('500');
  await fillPoint(page.getByTestId('point-0'), 'Kho tổng, Bình Dương');
  await fillPoint(page.getByTestId('point-1'), 'Cát Lái');

  const delivery = page.getByTestId('point-1');
  await delivery.getByRole('button', { name: 'Đặt ghim trên bản đồ' }).click();
  const dialog = page.getByRole('dialog', { name: 'Vị trí của địa chỉ' });
  await dialog.getByLabel('Tìm địa chỉ').click();
  // Chọn bằng phím: click() của Playwright có lúc tự cuộn trang phía sau, danh sách chạy khỏi con trỏ giữa cú bấm
  await expect(page.getByText(/^Cảng Cát Lái — /)).toBeVisible();
  await dialog.getByLabel('Tìm địa chỉ').press('ArrowDown');
  await dialog.getByLabel('Tìm địa chỉ').press('Enter');
  await expect(dialog.getByLabel('Vĩ độ')).toHaveValue('10.7640');
  await dialog.getByRole('button', { name: 'Dùng vị trí này' }).click();
  await delivery.getByRole('button', { name: 'Sửa ghim' }).click();
  await dialog.getByLabel('Vĩ độ').fill('10.7655');
  await dialog.getByRole('button', { name: 'Dùng vị trí này' }).click();
  await expect(delivery.getByText('Đã đặt ghim')).toBeVisible();

  await page.getByRole('button', { name: 'Lưu đơn' }).click();
  await expect(page).toHaveURL(/\/orders\/[0-9a-f-]{36}$/);
  const orderId = page.url().split('/').pop() ?? '';

  const [dispatcher, driver] = await Promise.all([
    apiLogin(DISPATCHER_PHONE),
    apiLogin(driverPhone(14), 'DRIVER_PWA'),
  ]);
  const tripId = await createTrip(dispatcher, orderId);
  const { vehicleId, driverId } = await pickVehicleAndDriver(
    dispatcher,
    '51C-900.09',
    driverPhone(14),
  );
  await assign(dispatcher, tripId, vehicleId, driverId);
  await dispatchTrip(dispatcher, tripId);
  const trip = await get(driver, `/api/v1/driver/trips/${tripId}`);
  expect(trip.stops[1]).toMatchObject({ lat: 10.7655, lng: 106.7915 });
});
