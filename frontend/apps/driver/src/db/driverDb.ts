import Dexie, { type EntityTable } from 'dexie';
import { v7 as uuidv7 } from 'uuid';
import {
  type DriverEventLocationInput,
  type DriverTrip,
  type DriverTripStop,
  type DriverTripTask,
} from '../api/driverApi.js';
import { DRIVER_APP_VERSION } from '../pwa/deviceIdentity.js';

export interface LocalTrip {
  id: string;
  status: string;
  updatedAt: string;
  data: Omit<DriverTrip, 'stops'>;
  /** Phiên bản giấy vận tải tài xế đã xem; máy chủ cao hơn thì phải báo thay đổi (Đ-37). */
  ackedWaybillVersion: number;
  /** Đã bấm từ chối, chờ máy chủ gỡ chuyến. */
  rejected: boolean;
}

export interface LocalStop {
  id: string;
  tripId: string;
  seq: number;
  status: string;
  data: Omit<DriverTripStop, 'tasks'>;
}

export interface LocalTask {
  id: string;
  stopId: string;
  tripId: string;
  status: string;
  data: DriverTripTask;
}

/**
 * `QUARANTINED`: máy chủ không xử lý được riêng sự kiện này (lỗi HTTP, kết quả lạ). Giữ trên máy, không tự gửi lại,
 * không chặn sự kiện khác; việc tài xế đã làm vẫn hiện trên máy.
 */
export type OutboxStatus = 'PENDING' | 'REJECTED' | 'QUARANTINED';

/** Sự kiện máy chủ chưa ghi nhận nhưng tài xế đã làm: kết quả của nó phải còn hiện trên máy. */
export const LOCAL_EFFECT_STATUSES: readonly OutboxStatus[] = ['PENDING', 'QUARANTINED'];

export interface OutboxEvent {
  eventId: string;
  type: string;
  tripId: string | null;
  stopId: string | null;
  stopTaskId: string | null;
  deviceTime: string;
  location: DriverEventLocationInput | null;
  appVersion: string;
  payload: Record<string, unknown>;
  status: OutboxStatus;
  createdAt: number;
  retryCount: number;
  lastError: string | null;
}

/**
 * - `PHOTO_UNREADABLE`: dữ liệu trên máy hỏng, chỉ còn cách chụp lại.
 * - `PHOTO_REFUSED`, `PHOTO_FORBIDDEN`: ảnh còn nguyên nhưng máy chủ hoặc S3 từ chối; có thể là lỗi chung của máy chủ.
 */
export type PhotoLossReason = 'PHOTO_UNREADABLE' | 'PHOTO_REFUSED' | 'PHOTO_FORBIDDEN';

/** `FAILED`: không tải lên được, không giữ các sự kiện sau; tài xế được mời chụp lại. */
export type LocalBlobStatus = 'PENDING' | 'UPLOADED' | 'FAILED';

export interface LocalBlob {
  blobId: string;
  eventId: string;
  mimeType: string;
  data: Blob;
  status: LocalBlobStatus;
  /** Khoá S3 định sẵn trên máy; sự kiện tham chiếu khoá này trước khi tải lên. */
  s3Key: string | null;
  sha256?: string;
  /** Chụp qua `<input capture>` khi camera không dùng được (Đ-03). */
  captureFallback?: boolean;
  /** Vì sao và khi nào ảnh thành `FAILED`; ảnh còn nguyên thì vẫn được thử gửi lại. */
  failReason?: PhotoLossReason;
  failedAt?: number;
  createdAt: number;
}

export interface MetaEntry {
  key: string;
  value: string;
}

/** Cơ sở dữ liệu cục bộ IndexedDB (Dexie, 6 bảng) cho ứng dụng tài xế offline-first (tab 5). */
export class TmsDriverDb extends Dexie {
  trips!: EntityTable<LocalTrip, 'id'>;
  stops!: EntityTable<LocalStop, 'id'>;
  tasks!: EntityTable<LocalTask, 'id'>;
  outbox!: EntityTable<OutboxEvent, 'eventId'>;
  blobs!: EntityTable<LocalBlob, 'blobId'>;
  meta!: EntityTable<MetaEntry, 'key'>;

  constructor(name = 'tms-driver-db') {
    super(name);
    this.version(1).stores({
      trips: 'id, status, updatedAt',
      stops: 'id, tripId, seq',
      tasks: 'id, stopId, tripId, status',
      outbox: 'eventId, status, deviceTime, createdAt',
      blobs: 'blobId, eventId, status',
      meta: 'key',
    });
  }
}

export const driverDb = new TmsDriverDb();

export interface RecordActionInput {
  eventId?: string;
  type: string;
  tripId?: string | null;
  stopId?: string | null;
  stopTaskId?: string | null;
  deviceTime?: string;
  location?: DriverEventLocationInput | null;
  payload?: Record<string, unknown>;
  /** Ảnh/chữ ký của sự kiện, ghi cùng giao dịch với sự kiện. */
  blobs?: LocalBlob[];
  nowMs?: number;
}

/** Ghi sự kiện vào outbox (và cập nhật bảng cục bộ nếu có) trong cùng một giao dịch Dexie. */
export async function recordDriverAction(
  db: TmsDriverDb,
  input: RecordActionInput,
  localMutation?: () => Promise<void>,
): Promise<OutboxEvent> {
  const nowMs = input.nowMs ?? Date.now();
  const entry: OutboxEvent = {
    eventId: input.eventId ?? uuidv7(),
    type: input.type,
    tripId: input.tripId ?? null,
    stopId: input.stopId ?? null,
    stopTaskId: input.stopTaskId ?? null,
    deviceTime: input.deviceTime ?? new Date(nowMs).toISOString(),
    location: input.location ?? null,
    appVersion: DRIVER_APP_VERSION,
    payload: input.payload ?? {},
    status: 'PENDING',
    createdAt: nowMs,
    retryCount: 0,
    lastError: null,
  };

  await db.transaction(
    'rw',
    [db.outbox, db.trips, db.stops, db.tasks, db.meta, db.blobs],
    async () => {
      await db.outbox.add(entry);
      if (input.blobs && input.blobs.length > 0) {
        await db.blobs.bulkAdd(input.blobs);
      }
      if (localMutation) {
        await localMutation();
      }
    },
  );

  return entry;
}

export async function hasPendingOutbox(db: TmsDriverDb): Promise<boolean> {
  const count = await db.outbox.count();
  return count > 0;
}

export async function isPendingOverdue(
  db: TmsDriverDb,
  warnMinutes: number,
  nowMs: number = Date.now(),
): Promise<boolean> {
  const oldest = await db.outbox.where('status').equals('PENDING').sortBy('createdAt');
  const first = oldest[0];
  if (!first) {
    return false;
  }
  return nowMs - first.createdAt >= warnMinutes * 60_000;
}

export async function getOrCreateDbDeviceId(db: TmsDriverDb): Promise<string> {
  const existing = await db.meta.get('deviceId');
  if (existing && existing.value.length > 0) {
    return existing.value;
  }
  const created = uuidv7();
  await db.meta.put({ key: 'deviceId', value: created });
  return created;
}
