import { expect, type Page, test } from '@playwright/test';

/**
 * Luồng 8 (tab 9): chuyến thuê ngoài và nhập bù hiện trên bảng kê với cờ. Luồng 9: chốt kỳ, sửa số liệu bị chặn, đề nghị
 * mở lại, Ban giám đốc duyệt, chốt lại ra phiên bản 2 (BR-24, BR-25). Cần stack cục bộ có RustFS, `ops/seed/seed.sql`
 * (hợp đồng tính kỳ theo lần giao cuối) và một nhà xe tạo ở màn "Nhà xe thuê ngoài". Hai luồng chạy nối tiếp: luồng 9
 * chốt đúng kỳ mà luồng 8 vừa đưa dòng vào.
 */
test.describe.configure({ mode: 'serial' });
test.setTimeout(90_000);

const PHOTO = Buffer.from([0xff, 0xd8, 0xff, 0xe0, 1, 2, 3, 4]);
const DISPATCHER = '+84900000002';
const ACCOUNTANT = '+84900000003';
const DIRECTOR = '+84900000004';

let customerName = '';
let tripCode = '';
let orderCode = '';

async function login(page: Page, phone: string) {
  await page.context().clearCookies();
  await page.goto('/login');
  await page.getByPlaceholder('0901234567 hoặc +84901234567').fill(phone);
  await page
    .getByPlaceholder('Nhập mật khẩu')
    .fill(process.env['E2E_PASSWORD'] ?? 'AnLog!2026#Demo');
  await page.getByRole('button', { name: 'Đăng nhập' }).click();
  await expect(page.getByText('Tổng quan quản trị')).toBeVisible();
}

/** Giờ Việt Nam cách đây `minutesAgo` phút, đúng dạng của ô `datetime-local`. */
function vietnamTime(minutesAgo: number): string {
  return new Date(Date.now() + 7 * 3_600_000 - minutesAgo * 60_000).toISOString().slice(0, 16);
}

async function openPeriod(page: Page, status: string) {
  await page.getByRole('menuitem', { name: 'Đối soát' }).click();
  await page.getByLabel('Khách hàng').fill(customerName);
  await page.locator('.ant-select-item-option', { hasText: customerName }).click();
  await page
    .getByRole('row', { name: new RegExp(status) })
    .first()
    .getByRole('button')
    .click();
  await expect(page.getByRole('cell', { name: orderCode })).toBeVisible();
}

test('chuyến thuê ngoài được nhập bù hiện trên bảng kê với cờ (DSP-05, BR-18)', async ({
  page,
}) => {
  await login(page, DISPATCHER);

  await page.getByRole('menuitem', { name: 'Đơn hàng' }).click();
  await page.getByRole('button', { name: 'Tạo đơn', exact: true }).click();
  await page.getByLabel('Khách hàng').click();
  const customer = page.locator('.ant-select-item-option').first();
  customerName = (await customer.innerText()).trim();
  await customer.click();
  await page.getByLabel('Khối lượng (kg)').first().fill('1000');
  await page.getByLabel('Số kiện').fill('10');
  await page.getByTestId('point-0').getByLabel('Địa chỉ', { exact: true }).fill('Kho, Bình Dương');
  await page.getByTestId('point-1').getByLabel('Địa chỉ', { exact: true }).fill('Đại lý, Long An');
  const created = page.waitForResponse(
    (r) => r.request().method() === 'POST' && r.url().endsWith('/api/v1/orders'),
  );
  await page.getByRole('button', { name: 'Lưu đơn' }).click();
  orderCode = ((await (await created).json()) as { order: { code: string } }).order.code;

  await page.getByRole('menuitem', { name: 'Điều phối' }).click();
  await page.getByText('Xe thuê ngoài', { exact: true }).click();
  await page.getByLabel('Nhà xe').click();
  await page.locator('.ant-select-item-option').first().click();
  await page.getByLabel('Biển số').fill('51C-999.98');
  await page.getByLabel('Tên tài xế').fill('Bác Sáu');
  // Có giờ dự kiến thì chuyến mới hiện trong "Sửa số liệu" (danh sách lọc theo ngày dự kiến)
  await page.getByLabel('Giờ đi dự kiến').fill(vietnamTime(70));
  await page.getByLabel('Giờ về dự kiến').fill(vietnamTime(-60));
  await page
    .getByRole('row', { name: new RegExp(orderCode) })
    .getByRole('checkbox')
    .check();
  const trip = page.waitForResponse(
    (r) => r.request().method() === 'POST' && r.url().endsWith('/api/v1/trips'),
  );
  await page.getByRole('button', { name: 'Tạo chuyến' }).click();
  tripCode = ((await (await trip).json()) as { code: string }).code;

  await page.getByRole('button', { name: 'Gửi (xe thuê ngoài đi)' }).click();
  await page.getByRole('button', { name: 'Nhập bù' }).click();
  const dialog = page.getByRole('dialog', { name: 'Nhập bù thay tài xế' });
  // Chuyến thuê ngoài gửi đi là chạy luôn (Đ-42) nên hộp nhập bù không hỏi giờ xuất phát
  for (const [index, minutes] of [50, 25].entries()) {
    await dialog.getByLabel('Giờ tới điểm').nth(index).fill(vietnamTime(minutes));
    await dialog
      .getByLabel('Giờ bắt đầu làm hàng')
      .nth(index)
      .fill(vietnamTime(minutes - 5));
    // BR-18: điểm đã làm hàng phải ghi người bốc dỡ, chọn lựa chọn đầu danh sách
    const handledBy = dialog.getByLabel('Người bốc dỡ').nth(index);
    await handledBy.click();
    await handledBy.press('Enter');
    await dialog
      .getByLabel('Giờ xong việc')
      .nth(index)
      .fill(vietnamTime(minutes - 10));
    await dialog
      .getByLabel('Giờ rời điểm')
      .nth(index)
      .fill(vietnamTime(minutes - 15));
  }
  await dialog.getByLabel('Giờ kết thúc chuyến').fill(vietnamTime(5));
  await dialog
    .getByLabel('Ảnh chứng từ (bắt buộc)')
    .setInputFiles({ name: 'bien-ban.jpg', mimeType: 'image/jpeg', buffer: PHOTO });
  await dialog.getByRole('button', { name: 'Ghi nhập bù' }).click();
  await expect(dialog).toBeHidden();

  await login(page, ACCOUNTANT);
  // Dòng bảng kê tạo từ sự kiện nên có thể trễ vài giây.
  await expect(async () => {
    await page.reload();
    await openPeriod(page, 'Đang mở');
  }).toPass({ timeout: 40_000 });
  await expect(
    page.getByRole('row', { name: new RegExp(orderCode) }).getByText('Nhập bù'),
  ).toBeVisible();
});

test('chốt kỳ, sửa bị chặn, mở lại được duyệt, chốt lại ra phiên bản 2 (BR-24, BR-25)', async ({
  page,
}) => {
  await login(page, ACCOUNTANT);
  await openPeriod(page, 'Đang mở');
  await page.getByRole('button', { name: 'Chốt kỳ' }).click();
  await page.getByRole('button', { name: 'Xác nhận', exact: true }).click();
  await expect(page.getByText('Phiên bản 1').first()).toBeVisible();

  await login(page, DISPATCHER);
  await page.getByRole('menuitem', { name: 'Sửa số liệu' }).click();
  await page
    .getByRole('row', { name: new RegExp(tripCode) })
    .getByRole('button', { name: 'Sửa số liệu' })
    .click();
  const dialog = page.getByRole('dialog');
  await dialog.getByLabel('Giá trị mới').fill('1000');
  await dialog.getByLabel('Lý do').click();
  await page.locator('.ant-select-item-option:visible').first().click();
  await dialog.getByLabel('Ghi chú').fill('Đọc nhầm đồng hồ');
  const rejected = page.waitForResponse((r) => r.url().endsWith('/corrections'));
  await dialog.getByRole('button', { name: 'Xác nhận' }).click();
  expect(((await (await rejected).json()) as { code: string }).code).toBe('PERIOD_CLOSED');

  await login(page, ACCOUNTANT);
  await openPeriod(page, 'Đã chốt');
  await page.getByRole('button', { name: 'Đề nghị mở lại' }).click();
  const reopen = page.getByRole('dialog', { name: 'Đề nghị mở lại' });
  await reopen.getByLabel('Lý do').click();
  await page.locator('.ant-select-item-option:visible').first().click();
  await reopen.getByLabel('Ghi chú').fill('Khách báo thiếu số liệu');
  await reopen.getByRole('button', { name: 'Xác nhận' }).click();
  await expect(reopen).toBeHidden();

  await login(page, DIRECTOR);
  await page.getByRole('menuitem', { name: 'Đối soát' }).click();
  await page.getByRole('tab', { name: 'Đề nghị mở lại' }).click();
  await page.getByRole('button', { name: 'Duyệt', exact: true }).first().click();
  await expect(page.getByText('Đã duyệt').first()).toBeVisible();

  await login(page, ACCOUNTANT);
  await openPeriod(page, 'Đang mở');
  await page.getByRole('button', { name: 'Chốt kỳ' }).click();
  await page.getByRole('button', { name: 'Xác nhận', exact: true }).click();
  await expect(page.getByText('Phiên bản 2').first()).toBeVisible();
});
