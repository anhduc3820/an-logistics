import {
  ApiError,
  type components,
  parseProblemDetails,
  type ProblemDetails,
  readBrowserCookie,
} from '@tms/api-client';
import { DRIVER_APP_VERSION } from '../pwa/deviceIdentity.js';

export type DriverEventBatchResult =
  'APPLIED' | 'APPLIED_WITH_FLAGS' | 'DUPLICATE' | 'CONFLICT' | 'REJECTED';

export interface DriverEventLocationInput {
  lat: number;
  lon: number;
  accuracyM?: number | null;
}

export interface DriverEventItemPayload {
  eventId: string;
  type: string;
  tripId?: string | null;
  stopId?: string | null;
  stopTaskId?: string | null;
  deviceTime: string;
  location?: DriverEventLocationInput | null;
  appVersion?: string | null;
  payload: Record<string, unknown>;
}

export interface DriverEventResultItem {
  eventId: string;
  result: DriverEventBatchResult;
  flags: string[];
  reasonCode?: string | null;
}

export interface DriverEventsBatchOutcome {
  results: DriverEventResultItem[];
  serverTime: string;
  upgradeRequired: boolean;
}

export interface DriverBootstrapData {
  openShift: { id: string; startedAt: string; lastActivityAt: string } | null;
  settings: {
    syncPendingWarnMin: number;
    driverMinAppVersion: string;
    sosHotline: string;
    driverHistoryDays: number;
    shiftAutoCloseIdleH: number;
  };
  reasonCodes: Array<{
    id: string;
    groupCode: string;
    code: string;
    label: string;
    requiresPhoto: boolean;
    requiresNote: boolean;
    sortOrder: number;
  }>;
  consent: {
    active: boolean;
    policyVersion: string | null;
    grantedAt: string | null;
    withdrawnAt: string | null;
  };
  serverTime: string;
  /** Khoá công khai VAPID; null khi máy chủ chưa cấu hình, thiếu ở bản đã lưu từ trước. */
  vapidPublicKey?: string | null;
}

/** Lấy từ hợp đồng, không viết tay: sai tên trường thì máy không biết ai đang đăng nhập và không đồng bộ gì. */
export type DriverMeData = Filled<
  Pick<Schema['CurrentUser'], 'id' | 'companyId' | 'fullName' | 'phone' | 'mustChangePassword'>
>;

export interface DriverClientLogEntry {
  level: 'INFO' | 'WARN' | 'ERROR';
  code: string;
  message: string;
  occurredAt?: string;
  appVersion?: string;
}

const MUTATING = new Set(['POST', 'PUT', 'PATCH', 'DELETE']);

function buildHeaders(method: string, hasBody: boolean): Headers {
  const headers = new Headers();
  headers.set('X-App-Version', DRIVER_APP_VERSION);
  if (hasBody) {
    headers.set('Content-Type', 'application/json');
  }
  if (MUTATING.has(method.toUpperCase())) {
    const xsrf = readBrowserCookie('XSRF-TOKEN');
    if (xsrf) {
      headers.set('X-XSRF-TOKEN', xsrf);
    }
  }
  return headers;
}

async function parseJsonSafe(res: Response): Promise<unknown> {
  const text = await res.text();
  if (!text) return undefined;
  try {
    return JSON.parse(text) as unknown;
  } catch {
    return undefined;
  }
}

/** Lỗi HTTP kèm thời gian máy chủ yêu cầu chờ (header `Retry-After`). */
export class ApiHttpError extends ApiError {
  readonly retryAfterMs: number | null;

  constructor(problem: ProblemDetails, retryAfterMs: number | null) {
    super(problem);
    this.retryAfterMs = retryAfterMs;
  }
}

function httpError(res: Response, parsed: unknown): ApiHttpError {
  const seconds = Number(res.headers.get('Retry-After') ?? Number.NaN);
  return new ApiHttpError(
    parseProblemDetails(parsed, res.status),
    Number.isFinite(seconds) ? seconds * 1000 : null,
  );
}

/** Yêu cầu treo sẽ giữ khoá đồng bộ mãi, nên mọi yêu cầu của bộ đồng bộ đều có thời hạn. */
const SYNC_TIMEOUT_MS = 30_000;
const PHOTO_TIMEOUT_MS = 120_000;

async function requestJson<T>(
  path: string,
  method: string,
  body?: unknown,
  timeoutMs?: number,
): Promise<T> {
  const res = await fetch(path, {
    ...(timeoutMs !== undefined ? { signal: AbortSignal.timeout(timeoutMs) } : {}),
    method,
    credentials: 'include',
    headers: buildHeaders(method, body !== undefined),
    ...(body !== undefined ? { body: JSON.stringify(body) } : {}),
  });
  const parsed = await parseJsonSafe(res);
  if (!res.ok) {
    throw httpError(res, parsed);
  }
  return parsed as T;
}

export async function loginDriver(phone: string, password: string): Promise<void> {
  await requestJson<unknown>('/api/v1/auth/login', 'POST', {
    phone,
    password,
    client: 'DRIVER_PWA',
  });
}

export async function logoutDriver(): Promise<void> {
  await requestJson<unknown>('/api/v1/auth/logout', 'POST');
}

export async function fetchMe(): Promise<DriverMeData> {
  return requestJson<DriverMeData>('/api/v1/me', 'GET');
}

export async function changePassword(currentPassword: string, newPassword: string): Promise<void> {
  await requestJson<unknown>('/api/v1/me/password', 'POST', { currentPassword, newPassword });
}

export async function fetchBootstrap(): Promise<DriverBootstrapData> {
  return requestJson<DriverBootstrapData>('/api/v1/driver/bootstrap', 'GET');
}

export async function submitConsent(
  action: 'GRANT' | 'WITHDRAW',
  policyVersion: string,
): Promise<void> {
  await requestJson<unknown>('/api/v1/driver/consents', 'POST', {
    action,
    policyVersion,
  });
}

/**
 * Gửi lô sự kiện tài xế. Khi máy chủ trả 426 APP_VERSION_UNSUPPORTED (Đ-03), vẫn trả về results[] và
 * serverTime kèm cờ upgradeRequired = true để hàng chờ được dọn trước khi hiện màn hình yêu cầu cập nhật.
 */
export async function sendEventsBatch(
  deviceId: string,
  events: DriverEventItemPayload[],
): Promise<DriverEventsBatchOutcome> {
  const res = await fetch('/api/v1/driver/events:batch', {
    method: 'POST',
    credentials: 'include',
    headers: buildHeaders('POST', true),
    body: JSON.stringify({ deviceId, events }),
    signal: AbortSignal.timeout(SYNC_TIMEOUT_MS),
  });
  const parsed = (await parseJsonSafe(res)) as Record<string, unknown> | undefined;

  if (res.status === 426 && parsed && Array.isArray(parsed['results'])) {
    return {
      results: parsed['results'] as DriverEventResultItem[],
      serverTime:
        typeof parsed['serverTime'] === 'string' ? parsed['serverTime'] : new Date().toISOString(),
      upgradeRequired: true,
    };
  }

  if (!res.ok) {
    throw httpError(res, parsed);
  }

  const data = parsed as { results: DriverEventResultItem[]; serverTime: string };
  return {
    results: data.results,
    serverTime: data.serverTime,
    upgradeRequired: false,
  };
}

export type UndeliverableEventPayload = components['schemas']['UndeliverableEventRequest'] & {
  reasonCode: string;
};

/** Bàn giao việc máy chủ không nhận cho văn phòng; trả về những mã đã giữ, chỉ những mã đó được xoá khỏi máy (Đ-62). */
export async function reportUndeliverable(
  deviceId: string,
  events: UndeliverableEventPayload[],
): Promise<string[]> {
  const body = await requestJson<components['schemas']['UndeliverableEventsResponse'] | undefined>(
    '/api/v1/driver/events/undeliverable',
    'POST',
    { deviceId, events },
    SYNC_TIMEOUT_MS,
  );
  return body?.accepted ?? [];
}

export async function sendClientLogs(
  deviceId: string,
  entries: DriverClientLogEntry[],
): Promise<void> {
  await requestJson<unknown>(
    '/api/v1/driver/client-logs',
    'POST',
    { deviceId, entries },
    SYNC_TIMEOUT_MS,
  );
}

type Schema = components['schemas'];

/**
 * Kiểu sinh từ OpenAPI để mọi trường là tuỳ chọn. Filled ghi lại điều máy chủ bảo đảm: trường có sẵn,
 * trừ các trường liệt kê ở Empty (có thể null). Tên và kiểu trường vẫn lấy từ api-client (tab 9).
 */
type Filled<T, Empty extends keyof T = never> = Omit<Required<T>, Empty> & {
  [K in Empty]-?: NonNullable<T[K]> | null;
};

export type DriverTripItem = Filled<Schema['DriverTripItem'], 'unit' | 'quantity' | 'weightKg'>;

export type DriverTripOrder = Omit<
  Filled<
    Schema['DriverTripOrder'],
    | 'customerName'
    | 'contractCode'
    | 'cargoDescription'
    | 'totalWeightKg'
    | 'totalVolumeM3'
    | 'totalPackages'
  >,
  'items'
> & { items: DriverTripItem[] };

export type DriverTripTask = Omit<
  Filled<
    Schema['DriverTripTask'],
    'contactName' | 'contactPhone' | 'windowFrom' | 'windowTo' | 'completedAt' | 'recipientName'
  >,
  'type'
> & { type: 'PICKUP' | 'DELIVERY' | null };

export type DriverTripStop = Omit<
  Filled<
    Schema['DriverTripStop'],
    | 'addressText'
    | 'lat'
    | 'lng'
    | 'geofenceRadiusM'
    | 'actualSeq'
    | 'arrivedAt'
    | 'workStartedAt'
    | 'departedAt'
    | 'handledBy'
  >,
  'tasks'
> & { tasks: DriverTripTask[] };

export type DriverTripOperator = Filled<
  Schema['DriverTripOperator'],
  'transportLicenseNo' | 'addressText' | 'phone'
>;

export type DriverTrip = Omit<
  Filled<
    Schema['DriverTrip'],
    | 'plannedStartAt'
    | 'plannedEndAt'
    | 'startedAt'
    | 'odometerStartKm'
    | 'completedAt'
    | 'vehiclePlate'
    | 'trailerPlate'
    | 'driverName'
  >,
  'operator' | 'orders' | 'stops'
> & { operator: DriverTripOperator; orders: DriverTripOrder[]; stops: DriverTripStop[] };

export type DriverTripsPage = Omit<Filled<Schema['DriverTripsPage']>, 'trips'> & {
  trips: DriverTrip[];
};

/** Kéo chuyến được giao và thay đổi kể từ con trỏ lần trước; null khi máy chủ chưa có endpoint. */
export async function fetchDriverTrips(since?: string | null): Promise<DriverTripsPage | null> {
  const qs = since ? `?since=${encodeURIComponent(since)}` : '';
  const res = await fetch(`/api/v1/driver/trips${qs}`, {
    method: 'GET',
    credentials: 'include',
    headers: buildHeaders('GET', false),
    signal: AbortSignal.timeout(SYNC_TIMEOUT_MS),
  });
  if (res.status === 404) {
    return null;
  }
  const parsed = await parseJsonSafe(res);
  if (!res.ok) {
    throw httpError(res, parsed);
  }
  return parsed as DriverTripsPage;
}

export type DriverPushSubscription =
  | { deviceId: string; endpoint: string; p256dh: string; auth: string; channel?: 'WEB_PUSH' }
  | { deviceId: string; channel: 'APNS'; apnsToken: string };

export async function registerPushSubscription(
  subscription: DriverPushSubscription,
): Promise<void> {
  await requestJson<unknown>('/api/v1/driver/push-subscriptions', 'POST', subscription);
}

export async function deletePushSubscription(deviceId: string): Promise<void> {
  await requestJson<unknown>(
    `/api/v1/driver/push-subscriptions?deviceId=${encodeURIComponent(deviceId)}`,
    'DELETE',
  );
}

export type DriverUploadRequest = Omit<Required<Schema['DriverUploadRequest']>, 'contentType'> & {
  contentType: 'image/jpeg' | 'image/png';
};

export type DriverPresignedUpload = Required<Schema['PresignedUpload']>;

/** Xin URL PUT ký sẵn cho đúng khoá đã định (DRV-05, Đ-39). */
export async function requestDriverUpload(
  req: DriverUploadRequest,
): Promise<DriverPresignedUpload> {
  return requestJson<DriverPresignedUpload>('/api/v1/driver/uploads', 'POST', req, SYNC_TIMEOUT_MS);
}

/** S3 từ chối ảnh; `status` là mã HTTP của S3. */
export class S3UploadError extends Error {
  readonly status: number;

  constructor(status: number) {
    super(`S3_PUT_FAILED_${String(status)}`);
    this.name = 'S3UploadError';
    this.status = status;
  }
}

/** PUT thẳng lên S3 bằng URL ký sẵn; không gửi cookie của ứng dụng cho S3. */
export async function putToPresignedUrl(upload: DriverPresignedUpload, data: Blob): Promise<void> {
  const res = await fetch(upload.url, {
    method: 'PUT',
    headers: upload.headers,
    body: data,
    signal: AbortSignal.timeout(PHOTO_TIMEOUT_MS),
  });
  if (!res.ok) {
    throw new S3UploadError(res.status);
  }
}
