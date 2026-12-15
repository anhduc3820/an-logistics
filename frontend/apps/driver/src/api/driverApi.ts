import { ApiError, type components, parseProblemDetails, readBrowserCookie } from '@tms/api-client';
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

export interface DriverMeData {
  userId: string;
  companyId: string;
  fullName: string;
  phone: string;
}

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

async function requestJson<T>(path: string, method: string, body?: unknown): Promise<T> {
  const res = await fetch(path, {
    method,
    credentials: 'include',
    headers: buildHeaders(method, body !== undefined),
    ...(body !== undefined ? { body: JSON.stringify(body) } : {}),
  });
  const parsed = await parseJsonSafe(res);
  if (!res.ok) {
    throw new ApiError(parseProblemDetails(parsed, res.status));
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
    throw new ApiError(parseProblemDetails(parsed, res.status));
  }

  const data = parsed as { results: DriverEventResultItem[]; serverTime: string };
  return {
    results: data.results,
    serverTime: data.serverTime,
    upgradeRequired: false,
  };
}

export async function sendClientLogs(
  deviceId: string,
  entries: DriverClientLogEntry[],
): Promise<void> {
  await requestJson<unknown>('/api/v1/driver/client-logs', 'POST', {
    deviceId,
    entries,
  });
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
  });
  if (res.status === 404) {
    return null;
  }
  const parsed = await parseJsonSafe(res);
  if (!res.ok) {
    throw new ApiError(parseProblemDetails(parsed, res.status));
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
  return requestJson<DriverPresignedUpload>('/api/v1/driver/uploads', 'POST', req);
}

/** PUT thẳng lên S3 bằng URL ký sẵn; không gửi cookie của ứng dụng cho S3. */
export async function putToPresignedUrl(upload: DriverPresignedUpload, data: Blob): Promise<void> {
  const res = await fetch(upload.url, { method: 'PUT', headers: upload.headers, body: data });
  if (!res.ok) {
    throw new Error(`S3_PUT_FAILED_${String(res.status)}`);
  }
}
