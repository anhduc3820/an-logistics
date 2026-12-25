import { expect, type Page, test } from '@playwright/test';
import { createHash, randomUUID } from 'node:crypto';
import {
  ADMIN_PHONE,
  dispatchedTrip,
  dispatchTrip,
  driverPhone,
  evt,
  get,
  login as apiLogin,
  post,
  sendEvents,
  stopEvents,
  uploadPhoto,
  type Session,
  type TripView,
} from './support/api';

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

/** Chốt kỳ đang mở trên màn hình. Kỳ chứa hôm nay nên luôn có ít nhất cảnh báo "chưa kết thúc" (Đ-71, TC-406-E1). */
async function closeOpenPeriod(page: Page) {
  await page.getByRole('button', { name: 'Chốt kỳ' }).click();
  const dialog = page.getByRole('dialog', { name: 'Chốt kỳ' });
  await expect(dialog.getByText(/Kỳ chưa kết thúc/)).toBeVisible();
  const confirm = dialog.getByRole('button', { name: 'Xác nhận', exact: true });
  await expect(confirm).toBeDisabled();
  for (const box of await dialog.getByRole('checkbox').all()) {
    await box.check();
  }
  await confirm.click();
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
  await closeOpenPeriod(page);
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
  await closeOpenPeriod(page);
  await expect(page.getByText('Phiên bản 2').first()).toBeVisible();
});

/** Nhập bù cả chuyến thuê ngoài đang `DRAFT`: gửi đi rồi ghi đủ mốc cho mọi điểm (BR-18). */
async function backfillTrip(dispatcher: Session, tripId: string) {
  await dispatchTrip(dispatcher, tripId);
  const now = new Date();
  const key = `proofs/${dispatcher.companyId}/${String(now.getUTCFullYear())}/${String(now.getUTCMonth() + 1).padStart(2, '0')}/${randomUUID()}.jpg`;
  const upload = await post(dispatcher, `/api/v1/trips/${tripId}/backfill-uploads`, {
    key,
    contentType: 'image/jpeg',
    contentLength: PHOTO.length,
    sha256: createHash('sha256').update(PHOTO).digest('hex'),
  });
  const put = await fetch(upload.url as string, {
    method: 'PUT',
    headers: upload.headers as Record<string, string>,
    body: PHOTO,
  });
  expect(put.ok).toBe(true);
  const { stops } = await get<TripView>(dispatcher, `/api/v1/trips/${tripId}`);
  // giờ sát hiện tại, cách nhau 1 ms: không trước lúc xuất phát, không ở tương lai
  const t0 = Date.now() - 1000;
  const events = stops.flatMap((stop) => [
    evt('STOP_ARRIVED', tripId, now, {}, { stopId: stop.id }),
    evt('STOP_WORK_STARTED', tripId, now, { handledBy: 'WAREHOUSE' }, { stopId: stop.id }),
    evt(
      'TASK_COMPLETED',
      tripId,
      now,
      { recipientName: 'Người nhận thử', paperworkCollected: true },
      { stopId: stop.id, stopTaskId: stop.tasks[0]?.id ?? '' },
    ),
    evt('STOP_DEPARTED', tripId, now, {}, { stopId: stop.id }),
  ]);
  events.push(evt('TRIP_COMPLETED', tripId, now));
  const { results } = await post(dispatcher, `/api/v1/trips/${tripId}/backfill-events`, {
    reasonCode: 'OUTSOURCED',
    documentPhotoKeys: [key],
    events: events.map(({ eventId, type, stopId, stopTaskId, payload }, index) => ({
      eventId,
      type,
      stopId,
      stopTaskId,
      payload,
      deviceTime: new Date(t0 + index).toISOString(),
    })),
  });
  expect(
    (results as { result: string }[]).every((r) => r.result.startsWith('APPLIED')),
    JSON.stringify(results),
  ).toBe(true);
}

/** TC-402-E1 (ENG-402): giao thất bại, chốt kỳ, giao lại xong; Kế toán thấy sai lệch và mở lại kỳ (BR-24, Đ-68). */
test('giao lại xong sau khi chốt kỳ hiện thành sai lệch, mở lại kỳ thì hết (BR-24)', async ({
  page,
}) => {
  const [admin, dispatcher, accountant, driver] = await Promise.all([
    apiLogin(ADMIN_PHONE),
    apiLogin(DISPATCHER),
    apiLogin(ACCOUNTANT),
    apiLogin(driverPhone(13), 'DRIVER_PWA'),
  ]);
  const { tripId, orderId } = await dispatchedTrip(
    dispatcher,
    admin,
    '51C-900.04',
    driverPhone(13),
  );
  const [pickup, delivery] = (await get<TripView>(driver, `/api/v1/driver/trips/${tripId}`)).stops;
  if (!pickup || !delivery) {
    throw new Error('chuyến phải có điểm lấy và điểm giao');
  }
  const t0 = Date.now() - 120_000;
  const at = (s: number) => new Date(t0 + s * 1000);
  const results = await sendEvents(
    driver,
    [
      evt('TRIP_ACCEPTED', tripId, at(0)),
      evt('TRIP_STARTED', tripId, at(5), {
        odometerKm: 1000,
        odometerPhotoKey: await uploadPhoto(driver),
      }),
      ...stopEvents(tripId, pickup, at(10)),
      evt('STOP_ARRIVED', tripId, at(30), {}, { stopId: delivery.id }),
      evt(
        'TASK_FAILED',
        tripId,
        at(35),
        {
          reasonCode: 'WRONG_ADDRESS',
          failureParty: 'CUSTOMER',
          note: 'Sai địa chỉ',
          photoKeys: [await uploadPhoto(driver)],
        },
        { stopId: delivery.id, stopTaskId: delivery.tasks[0]?.id ?? '' },
      ),
    ],
    randomUUID(),
  );
  expect(
    results.every((r) => r.startsWith('APPLIED')),
    JSON.stringify(results),
  ).toBe(true);

  // Dòng bảng kê tạo từ sự kiện; khách mới nên chỉ có một kỳ
  type Period = { id: string; version: number; lineCount: number };
  let order = await get(dispatcher, `/api/v1/orders/${orderId}`);
  let period: Period | undefined;
  await expect(async () => {
    order = await get(dispatcher, `/api/v1/orders/${orderId}`);
    const periods = await get(
      accountant,
      `/api/v1/settlement/periods?customerId=${order.order.customerId as string}`,
    );
    period = (periods.items as Period[])[0];
    expect(period?.lineCount).toBe(1);
  }).toPass({ timeout: 20_000 });
  const failedPoint = (order.points as { id: string; type: string }[]).find(
    (p) => p.type === 'DELIVERY',
  );
  await post(dispatcher, `/api/v1/orders/${orderId}/reschedule`, {
    pointId: failedPoint?.id,
    reasonCode: 'RECEIVER_CLOSED',
    version: order.order.version,
  });
  const carriers = await get(dispatcher, '/api/v1/carriers');
  const start = Date.now() + 86_400_000;
  const second = await post(
    dispatcher,
    '/api/v1/trips',
    {
      orderIds: [orderId],
      plannedStartAt: new Date(start).toISOString(),
      plannedEndAt: new Date(start + 8 * 3_600_000).toISOString(),
      kind: 'OUTSOURCED',
      outsource: {
        carrierId: (carriers as { id: string }[])[0]?.id,
        carrierPlate: '51C-999.97',
        driverName: 'Bác Bảy',
        driverPhone: '0902000002',
      },
    },
    201,
  );
  const readiness = await get(
    accountant,
    `/api/v1/settlement/periods/${period?.id ?? ''}/readiness`,
  );
  await post(accountant, `/api/v1/settlement/periods/${period?.id ?? ''}/close`, {
    version: period?.version,
    acknowledgedWarnings: (readiness.findings as { code: string }[]).map((f) => f.code),
  });
  await backfillTrip(dispatcher, second.id as string);

  const code = order.order.code as string;
  await login(page, ACCOUNTANT);
  await page.getByRole('menuitem', { name: 'Đối soát' }).click();
  await page.getByRole('tab', { name: /Sai lệch sau chốt/ }).click();
  const row = page.getByRole('row', { name: new RegExp(code) });
  // AC1: danh sách tự tải lại, không cần tải lại trang
  await expect(row).toContainText(second.code as string, { timeout: 60_000 });
  await row.getByRole('button').first().click();
  await page.getByRole('button', { name: 'Đề nghị mở lại' }).click();
  const reopen = page.getByRole('dialog', { name: 'Đề nghị mở lại' });
  await reopen.getByLabel('Lý do').click();
  await page.locator('.ant-select-item-option:visible').first().click();
  await reopen.getByLabel('Ghi chú').fill('Giao lại xong sau khi chốt');
  await reopen.getByRole('button', { name: 'Xác nhận' }).click();
  await expect(reopen).toBeHidden();

  const director = await apiLogin(DIRECTOR);
  const requests = await get(
    director,
    `/api/v1/settlement/reopen-requests?status=PENDING&periodId=${period?.id ?? ''}`,
  );
  const request = (requests.items as { id: string; version: number }[])[0];
  await post(director, `/api/v1/settlement/reopen-requests/${request?.id ?? ''}/approve`, {
    version: request?.version,
  });
  const open = await get(
    accountant,
    `/api/v1/settlement/discrepancies?status=OPEN&periodId=${period?.id ?? ''}`,
  );
  expect(open.total).toBe(0);
});
