import { createHash, randomUUID } from 'node:crypto';
import { expect, request, type APIRequestContext } from '@playwright/test';

/**
 * Trợ giúp cho các luồng đầu cuối chạy qua REST (luồng 4–7, tab 9): đăng nhập bằng tài khoản seed (`ops/seed`), dựng
 * đơn và chuyến, đóng vai tài xế gửi lô sự kiện. Các luồng này kiểm hành vi của máy chủ khi tài xế mất mạng và đồng bộ
 * lại, nên dùng hàng chờ sự kiện giả lập (gửi dồn một lô, giờ thiết bị cũ) thay vì bật/tắt mạng của trình duyệt.
 * Cần stack chạy thật (API, PostgreSQL, Redis, RustFS) và `ops/seed/seed.sql`; biến `E2E_API_URL` (mặc định
 * http://localhost:8080) và `E2E_PASSWORD` (mật khẩu demo).
 */
export const API_URL = process.env['E2E_API_URL'] ?? 'http://localhost:8080';
const PASSWORD = process.env['E2E_PASSWORD'] ?? 'AnLog!2026#Demo';

export const ADMIN_PHONE = '+84900000001';
export const DISPATCHER_PHONE = '+84900000002';
/** Tài xế giả lập 001…060 của seed, mỗi luồng dùng một người để không vướng nhau. */
export const driverPhone = (n: number): string => `+84900001${String(n).padStart(3, '0')}`;

const JPEG = Buffer.from([0xff, 0xd8, 0xff, 0xe0, 1, 2, 3, 4]);

export interface Session {
  ctx: APIRequestContext;
  xsrf: string;
  companyId: string;
}

export async function login(phone: string, client: 'WEB' | 'DRIVER_PWA' = 'WEB'): Promise<Session> {
  const ctx = await request.newContext({ baseURL: API_URL });
  const res = await ctx.post('/api/v1/auth/login', { data: { phone, password: PASSWORD, client } });
  expect(res.status(), `đăng nhập ${phone}`).toBe(200);
  const companyId = (await res.json()).companyId as string;
  let xsrf = await xsrfOf(ctx);
  if (!xsrf) {
    await ctx.get('/api/v1/me');
    xsrf = await xsrfOf(ctx);
  }
  return { ctx, xsrf, companyId };
}

async function xsrfOf(ctx: APIRequestContext): Promise<string> {
  const state = await ctx.storageState();
  return state.cookies.find((c) => c.name === 'XSRF-TOKEN')?.value ?? '';
}

export async function get<T = any>(s: Session, path: string): Promise<T> {
  const res = await s.ctx.get(path);
  expect(res.status(), `GET ${path}`).toBe(200);
  return (await res.json()) as T;
}

export async function post(
  s: Session,
  path: string,
  data: unknown = {},
  expected = 200,
): Promise<any> {
  const res = await s.ctx.post(path, {
    data,
    headers: { 'X-XSRF-TOKEN': s.xsrf, 'X-App-Version': '9.0.0' },
  });
  expect(res.status(), `POST ${path}: ${await res.text()}`).toBe(expected);
  return res.status() === 204 ? null : res.json();
}

/** Khách không đòi bằng chứng, để luồng không phải chụp ảnh hay ký (bằng chứng đã có luồng 3). */
export async function createCustomer(
  admin: Session,
  proofs: { pickupMinPhotos?: number } = {},
): Promise<string> {
  const code = `E2E-${randomUUID().slice(0, 8)}`;
  const res = await post(
    admin,
    '/api/v1/customers',
    {
      code,
      name: `Khách đầu cuối ${code}`,
      pickupMinPhotos: 0,
      deliveryMinPhotos: 0,
      signatureRequired: false,
      recipientNameRequired: false,
      ...proofs,
    },
    201,
  );
  return (res.id ?? res.customer?.id) as string;
}

const point = (seq: number, type: 'PICKUP' | 'DELIVERY', addressText: string) => ({
  seq,
  type,
  addressText,
  lat: 10.77,
  lng: 106.7,
  contactName: 'Anh Tư',
  contactPhone: '0901000001',
});

export async function createOrder(dispatcher: Session, customerId: string): Promise<string> {
  const res = await post(
    dispatcher,
    '/api/v1/orders',
    {
      type: 'DELIVERY',
      customerId,
      sourceChannel: 'PHONE',
      cargoDescription: 'Gạo bao',
      totalWeightKg: 1000,
      points: [point(1, 'PICKUP', 'Kho Long Hậu'), point(2, 'DELIVERY', 'Đại lý A')],
    },
    201,
  );
  return res.order.id as string;
}

let slot = 0;

/**
 * Mỗi chuyến một khoảng giờ riêng để không vướng cảnh báo trùng lịch (BR-09). Giữ trong khoảng ~130 ngày tới: giấy tờ
 * xe của `ops/seed` hết hạn 30/06/2027, chuyến xa hơn bị chặn gán (BR-07, DOCUMENT_EXPIRED).
 */
export async function createTrip(dispatcher: Session, ...orderIds: string[]): Promise<string> {
  slot += 1;
  const start = new Date(
    Date.now() + (3 + slot * 2 + Math.floor(Math.random() * 60) * 2) * 86_400_000,
  );
  const res = await post(
    dispatcher,
    '/api/v1/trips',
    {
      orderIds,
      plannedStartAt: start.toISOString(),
      plannedEndAt: new Date(start.getTime() + 8 * 3_600_000).toISOString(),
    },
    201,
  );
  return res.id as string;
}

export async function tripVersion(dispatcher: Session, tripId: string): Promise<number> {
  return (await get(dispatcher, `/api/v1/trips/${tripId}`)).version as number;
}

/**
 * Xe và tài xế của seed, chọn theo biển số và số điện thoại (thứ tự danh sách không cố định). Dùng xe tải 1,5 tấn
 * hoặc 3,5 tấn còn giấy tờ: seed xếp loại xe xoay vòng theo số xe (01 đầu kéo, 02 rơ-moóc, 03 1,5 tấn, 04 3,5 tấn,
 * 05 8 tấn…), 51C-900.05 hết hạn đăng kiểm, 51C-900.10 sắp hết hạn.
 */
export async function pickVehicleAndDriver(
  dispatcher: Session,
  plate: string,
  phone: string,
): Promise<{ vehicleId: string; driverId: string }> {
  const vehicles = await get(dispatcher, '/api/v1/vehicles?size=50');
  const drivers = await get(dispatcher, '/api/v1/drivers?size=100');
  const vehicle = (vehicles.items as { id: string; plate: string }[]).find(
    (v) => v.plate === plate,
  );
  const driver = (drivers.items as { id: string; phone: string }[]).find((d) => d.phone === phone);
  expect(vehicle, `xe ${plate} trong seed`).toBeDefined();
  expect(driver, `tài xế ${phone} trong seed`).toBeDefined();
  return { vehicleId: vehicle!.id, driverId: driver!.id };
}

export async function assign(
  dispatcher: Session,
  tripId: string,
  vehicleId: string,
  driverId: string,
): Promise<void> {
  await post(dispatcher, `/api/v1/trips/${tripId}/assign`, {
    vehicleId,
    driverId,
    version: await tripVersion(dispatcher, tripId),
  });
}

export async function dispatchTrip(dispatcher: Session, tripId: string): Promise<void> {
  await post(dispatcher, `/api/v1/trips/${tripId}/dispatch`, {
    version: await tripVersion(dispatcher, tripId),
  });
}

export interface DriverEvent {
  eventId: string;
  type: string;
  tripId?: string;
  stopId?: string | null;
  stopTaskId?: string | null;
  deviceTime: string;
  payload: Record<string, unknown>;
}

export const evt = (
  type: string,
  tripId: string,
  at: Date,
  payload: Record<string, unknown> = {},
  ids: { stopId?: string; stopTaskId?: string } = {},
): DriverEvent => ({
  eventId: randomUUID(),
  type,
  tripId,
  stopId: ids.stopId ?? null,
  stopTaskId: ids.stopTaskId ?? null,
  deviceTime: at.toISOString(),
  payload,
});

/** Tải ảnh lên S3 như app tài xế: xin URL ký sẵn rồi PUT (tab 5 § Ảnh và chữ ký). */
export async function uploadPhoto(driver: Session): Promise<string> {
  const now = new Date();
  const key = `proofs/${driver.companyId}/${now.getUTCFullYear()}/${String(now.getUTCMonth() + 1).padStart(2, '0')}/${randomUUID()}.jpg`;
  const presigned = await post(driver, '/api/v1/driver/uploads', {
    key,
    contentType: 'image/jpeg',
    contentLength: JPEG.length,
    sha256: createHash('sha256').update(JPEG).digest('hex'),
  });
  const put = await fetch(presigned.url as string, {
    method: 'PUT',
    headers: presigned.headers as Record<string, string>,
    body: JPEG,
  });
  expect(put.ok, `PUT ảnh lên S3 (${put.status}): ${await put.text()}`).toBe(true);
  return key;
}

export async function sendEvents(
  driver: Session,
  events: DriverEvent[],
  deviceId: string,
): Promise<string[]> {
  const res = await post(driver, '/api/v1/driver/events:batch', { deviceId, events });
  return (res.results as { result: string }[]).map((r) => r.result);
}

export interface TripView {
  stops: { id: string; tasks: { id: string }[] }[];
}

/** Dựng chuyến đã gửi cho tài xế: khách không đòi bằng chứng, một đơn hai điểm. */
export async function dispatchedTrip(
  dispatcher: Session,
  admin: Session,
  plate: string,
  phone: string,
  proofs: { pickupMinPhotos?: number } = {},
): Promise<{ tripId: string; orderId: string }> {
  const orderId = await createOrder(dispatcher, await createCustomer(admin, proofs));
  const tripId = await createTrip(dispatcher, orderId);
  const { vehicleId, driverId } = await pickVehicleAndDriver(dispatcher, plate, phone);
  await assign(dispatcher, tripId, vehicleId, driverId);
  await dispatchTrip(dispatcher, tripId);
  return { tripId, orderId };
}

/** Chuỗi sự kiện làm hết một điểm: đến, bắt đầu bốc/dỡ, xong việc, rời. */
export function stopEvents(
  tripId: string,
  stop: { id: string; tasks: { id: string }[] },
  start: Date,
): DriverEvent[] {
  const t = (s: number) => new Date(start.getTime() + s * 1000);
  return [
    evt('STOP_ARRIVED', tripId, t(0), {}, { stopId: stop.id }),
    evt('STOP_WORK_STARTED', tripId, t(5), { handledBy: 'WAREHOUSE' }, { stopId: stop.id }),
    evt(
      'TASK_COMPLETED',
      tripId,
      t(10),
      { photoKeys: [] },
      { stopId: stop.id, stopTaskId: stop.tasks[0].id },
    ),
    evt('STOP_DEPARTED', tripId, t(15), {}, { stopId: stop.id }),
  ];
}
