import { ApiError } from '@tms/api-client';
import { ApiHttpError } from '../api/driverApi.js';
import { type TmsDriverDb } from '../db/driverDb.js';

export type SyncErrorKind =
  'TRANSIENT' | 'UNAUTHORIZED' | 'PASSWORD_CHANGE' | 'UPGRADE' | 'REFUSED' | 'SERVER_ERROR';

/** Mã lỗi 403 khi tài khoản còn mật khẩu do quản trị đặt (tab 4, Đ-67). */
export const PASSWORD_CHANGE_REQUIRED = 'PASSWORD_CHANGE_REQUIRED';

const TRANSIENT_STATUS = new Set([408, 429, 502, 503, 504]);
const REFUSED_STATUS = new Set([400, 413, 422]);

/** Mã HTTP không có trong danh sách coi như lỗi máy chủ; lỗi không có mã HTTP là lỗi mạng hoặc quá thời hạn. */
export function classifySyncError(err: unknown): SyncErrorKind {
  if (!(err instanceof ApiError)) {
    return 'TRANSIENT';
  }
  if (err.status === 401) {
    return 'UNAUTHORIZED';
  }
  if (err.code === PASSWORD_CHANGE_REQUIRED) {
    return 'PASSWORD_CHANGE';
  }
  // Mọi đường của máy chủ, trừ lô sự kiện, trả 426 cho ứng dụng cũ mà không xử lý gì (Đ-03)
  if (err.status === 426) {
    return 'UPGRADE';
  }
  if (TRANSIENT_STATUS.has(err.status)) {
    return 'TRANSIENT';
  }
  return REFUSED_STATUS.has(err.status) ? 'REFUSED' : 'SERVER_ERROR';
}

export const RETRY_STEPS_MS = [20_000, 40_000, 80_000, 160_000, 300_000] as const;
export const MAX_WAIT_MS = 300_000;
const JITTER = 0.1;

/** Lần lỗi thứ `attempt` (từ 1) chờ bao lâu; lệch ngẫu nhiên để các máy không gửi lại cùng lúc. */
export function nextWaitMs(
  attempt: number,
  retryAfterMs: number | null,
  random: () => number,
): number {
  const step = RETRY_STEPS_MS[Math.min(attempt, RETRY_STEPS_MS.length) - 1] ?? MAX_WAIT_MS;
  return Math.min(MAX_WAIT_MS, Math.max(step * (1 - JITTER * random()), retryAfterMs ?? 0));
}

export function retryAfterOf(err: unknown): number | null {
  return err instanceof ApiHttpError ? err.retryAfterMs : null;
}

export interface RetryState {
  attempt: number;
  until: number;
  /** Sự kiện đầu lô và số lần liên tiếp máy chủ trả lỗi 500 cho lô bắt đầu bằng nó. */
  headId?: string | undefined;
  headErrors?: number;
  /** Lần gần nhất thử tách từng sự kiện sau lỗi 500. */
  isolatedAt?: number | undefined;
}

export const SERVER_ERRORS_BEFORE_ISOLATION = 2;
export const ISOLATION_INTERVAL_MS = 3_600_000;
/** Bấy nhiêu sự kiện đơn lẻ liên tiếp đều lỗi thì coi là máy chủ hỏng chung, không phải sự kiện hỏng. */
export const MAX_PROBES = 3;

/** Lần gửi thứ ba của cùng một lô sau hai lỗi 500 thì tách từng sự kiện, tối đa mỗi giờ một lần. */
export function shouldIsolate(
  state: RetryState | null,
  headId: string | undefined,
  now: number,
): boolean {
  return (
    state !== null &&
    state.headId === headId &&
    (state.headErrors ?? 0) >= SERVER_ERRORS_BEFORE_ISOLATION &&
    (state.isolatedAt === undefined || now - state.isolatedAt >= ISOLATION_INTERVAL_MS)
  );
}

const RETRY_KEY = 'syncRetry';
const SOS_RETRY_KEY = 'sosRetryAt';

/** Còn phải chờ không. Mốc xa hơn mức chờ tối đa là do đồng hồ máy bị chỉnh lùi: bỏ qua. */
export function isWaiting(until: number, now: number): boolean {
  return now < until && until - now <= MAX_WAIT_MS;
}

/** Nằm trong `meta` để tắt mở ứng dụng không làm mất thời gian chờ. */
export async function readRetryState(db: TmsDriverDb): Promise<RetryState | null> {
  const row = await db.meta.get(RETRY_KEY);
  return row ? (JSON.parse(row.value) as RetryState) : null;
}

export async function writeRetryState(db: TmsDriverDb, state: RetryState): Promise<void> {
  await db.meta.put({ key: RETRY_KEY, value: JSON.stringify(state) });
}

export async function clearRetryState(db: TmsDriverDb): Promise<void> {
  await db.meta.delete(RETRY_KEY);
}

export async function readSosRetryAt(db: TmsDriverDb): Promise<number> {
  return Number((await db.meta.get(SOS_RETRY_KEY))?.value ?? 0);
}

export async function writeSosRetryAt(db: TmsDriverDb, at: number): Promise<void> {
  await db.meta.put({ key: SOS_RETRY_KEY, value: String(at) });
}

export async function clearSosRetryAt(db: TmsDriverDb): Promise<void> {
  await db.meta.delete(SOS_RETRY_KEY);
}
