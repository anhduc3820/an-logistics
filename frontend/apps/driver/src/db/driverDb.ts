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
const LOCAL_EFFECT_STATUSES: readonly OutboxStatus[] = ['PENDING', 'QUARANTINED'];

export interface OutboxEvent {
  eventId: string;
  /** Tài xế đã bấm; chỉ gửi trong phiên của chính người đó. `null`: không rõ của ai (`OWNER_UNKNOWN`). */
  ownerUserId: string | null;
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
  /** Lý do máy chủ từ chối, gửi kèm khi bàn giao cho văn phòng. */
  reasonCode?: string;
  /** Văn phòng đã được báo, nhưng việc còn ở máy vì vẫn có thể gửi được (thiếu ảnh, SOS). */
  reportedAt?: number;
  /** Đang chờ GPS tới lúc này (giờ máy); chưa gửi để toạ độ kịp gắn vào (Đ-76). */
  locationWaitUntil?: number;
}

/** Quá thời hạn của `getCurrentPosition` (10 giây, tab 5) một chút: sau đó gửi không kèm toạ độ. */
export const LOCATION_WAIT_MS = 12_000;

/** Toạ độ của sự kiện `eventId` đang được lấy, sẽ gắn sau bằng `attachLocation`. */
export interface AwaitingLocation {
  awaitingLocation: true;
  eventId: string;
}

export type ActionLocation = DriverEventLocationInput | AwaitingLocation | null;

const isAwaiting = (location: ActionLocation | undefined): location is AwaitingLocation =>
  location !== null && location !== undefined && 'awaitingLocation' in location;

/** Đồng hồ máy bị chỉnh lùi thì cũng không chờ quá `LOCATION_WAIT_MS`. */
export function isAwaitingLocation(ev: OutboxEvent, nowMs: number): boolean {
  const left = (ev.locationWaitUntil ?? 0) - nowMs;
  return left > 0 && left <= LOCATION_WAIT_MS;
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

/** Việc đã bàn giao cho văn phòng: sự kiện không còn trên máy nhưng kết quả của nó vẫn phải hiện. */
export interface HandedOverEvent {
  eventId: string;
  ownerUserId: string;
  type: string;
  tripId: string | null;
  stopId: string | null;
  stopTaskId: string | null;
  deviceTime: string;
  payload: Record<string, unknown>;
  createdAt: number;
}

/** Người đang có chuyến trên máy, cũng là người bấm mọi thao tác mới; giữ lại sau khi đăng xuất. */
export const OWNER_KEY = 'tripsOwner';
/** Đã hết phiên và chưa biết ai đăng nhập tiếp: không được gửi gì. Chỉ `claimLocalTrips` gỡ. */
export const NO_SESSION_KEY = 'noSession';
export const OWNER_UNKNOWN = 'OWNER_UNKNOWN';

/**
 * Gán chủ cho sự kiện chưa có: lúc nâng cấp từ phiên bản 1, và khi một tab còn chạy mã cũ ghi thêm sau đó (Dexie mã cũ
 * vẫn mở được cơ sở dữ liệu mới). Trước phiên bản 2 mọi sự kiện đều do người đang có chuyến trên máy bấm.
 */
async function assignOwner(
  outbox: EntityTable<OutboxEvent, 'eventId'>,
  meta: EntityTable<MetaEntry, 'key'>,
): Promise<void> {
  const owner = (await meta.get(OWNER_KEY))?.value;
  await outbox
    .filter((ev) => (ev as Partial<OutboxEvent>).ownerUserId === undefined)
    .modify(
      owner
        ? { ownerUserId: owner }
        : { ownerUserId: null, status: 'QUARANTINED', lastError: OWNER_UNKNOWN },
    );
}

/** Cơ sở dữ liệu cục bộ IndexedDB (Dexie, 7 bảng) cho ứng dụng tài xế offline-first (tab 5). */
export class TmsDriverDb extends Dexie {
  trips!: EntityTable<LocalTrip, 'id'>;
  stops!: EntityTable<LocalStop, 'id'>;
  tasks!: EntityTable<LocalTask, 'id'>;
  outbox!: EntityTable<OutboxEvent, 'eventId'>;
  blobs!: EntityTable<LocalBlob, 'blobId'>;
  meta!: EntityTable<MetaEntry, 'key'>;
  handedOver!: EntityTable<HandedOverEvent, 'eventId'>;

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
    // Giữ nguyên phiên bản 1 ở trên: máy đang dùng bản cũ phải nâng cấp được mà không mất hàng chờ
    this.version(2)
      .stores({
        outbox: 'eventId, status, deviceTime, createdAt, ownerUserId',
        handedOver: 'eventId, tripId, ownerUserId',
      })
      .upgrade((tx) =>
        assignOwner(
          tx.table('outbox') as EntityTable<OutboxEvent, 'eventId'>,
          tx.table('meta') as EntityTable<MetaEntry, 'key'>,
        ),
      );
  }
}

export const driverDb = new TmsDriverDb();

/** Chạy ở mỗi lượt đồng bộ nên phải rẻ: sự kiện chưa có chủ không nằm trong chỉ mục, chỉ quét bảng khi hai số lệch. */
export async function adoptOwnerlessEvents(db: TmsDriverDb): Promise<void> {
  const [all, owned] = await Promise.all([
    db.outbox.count(),
    db.outbox.orderBy('ownerUserId').count(),
  ]);
  if (all === owned) {
    return;
  }
  await db.transaction('rw', db.outbox, db.meta, () => assignOwner(db.outbox, db.meta));
}

/** Người đang có chuyến trên máy. */
export async function readOwner(db: TmsDriverDb): Promise<string | null> {
  return (await db.meta.get(OWNER_KEY))?.value ?? null;
}

/** Người mà phiên hiện tại thuộc về; `null` khi đã hết phiên hoặc chưa rõ ai vừa đăng nhập. */
export async function readSessionOwner(db: TmsDriverDb): Promise<string | null> {
  return (await db.meta.get(NO_SESSION_KEY)) ? null : readOwner(db);
}

/** Sự kiện của một tài xế, theo trạng thái nếu có. Mọi nơi đọc hàng chờ phải đi qua đây. */
export async function eventsOf(
  db: TmsDriverDb,
  owner: string | null,
  statuses?: readonly OutboxStatus[],
): Promise<OutboxEvent[]> {
  if (owner === null) {
    return [];
  }
  const own = db.outbox.where('ownerUserId').equals(owner);
  return (statuses ? own.filter((ev) => statuses.includes(ev.status)) : own).toArray();
}

/** Sự kiện không rõ của ai: không gửi được dưới tên ai, chỉ bàn giao cho văn phòng. */
export async function ownerlessEvents(db: TmsDriverDb): Promise<OutboxEvent[]> {
  return db.outbox
    .where('status')
    .equals('QUARANTINED')
    .filter((ev) => ev.ownerUserId === null)
    .toArray();
}

/** Việc tài xế đã làm mà máy chủ chưa ghi nhận, kể cả việc đã bàn giao: kết quả của nó phải còn hiện trên máy. */
export async function localEffectEvents(
  db: TmsDriverDb,
  owner: string | null,
): Promise<(OutboxEvent | HandedOverEvent)[]> {
  if (owner === null) {
    return [];
  }
  return [
    ...(await eventsOf(db, owner, LOCAL_EFFECT_STATUSES)),
    ...(await db.handedOver.where('ownerUserId').equals(owner).toArray()),
  ];
}

/** Ảnh thuộc sự kiện của một tài xế. */
export async function blobsOf(
  db: TmsDriverDb,
  owner: string | null,
  status: LocalBlobStatus,
): Promise<LocalBlob[]> {
  const blobs = await db.blobs.where('status').equals(status).toArray();
  if (blobs.length === 0 || owner === null) {
    return [];
  }
  const own = new Set(await db.outbox.where('ownerUserId').equals(owner).primaryKeys());
  return blobs.filter((blob) => own.has(blob.eventId));
}

export interface RecordActionInput {
  eventId?: string;
  type: string;
  tripId?: string | null;
  stopId?: string | null;
  stopTaskId?: string | null;
  deviceTime?: string;
  location?: ActionLocation;
  payload?: Record<string, unknown>;
  /** Ảnh/chữ ký của sự kiện, ghi cùng giao dịch với sự kiện. */
  blobs?: LocalBlob[];
  nowMs?: number;
}

/**
 * Ghi sự kiện vào outbox (và cập nhật bảng cục bộ nếu có) trong cùng một giao dịch Dexie, dưới tên người đang có
 * chuyến trên máy. Không biết là ai thì từ chối ghi.
 */
export async function recordDriverAction(
  db: TmsDriverDb,
  input: RecordActionInput,
  localMutation?: () => Promise<void>,
): Promise<OutboxEvent> {
  const nowMs = input.nowMs ?? Date.now();
  const awaiting = isAwaiting(input.location) ? input.location : null;
  const entry: Omit<OutboxEvent, 'ownerUserId'> = {
    eventId: input.eventId ?? awaiting?.eventId ?? uuidv7(),
    type: input.type,
    tripId: input.tripId ?? null,
    stopId: input.stopId ?? null,
    stopTaskId: input.stopTaskId ?? null,
    deviceTime: input.deviceTime ?? new Date(nowMs).toISOString(),
    location: isAwaiting(input.location) ? null : (input.location ?? null),
    appVersion: DRIVER_APP_VERSION,
    payload: input.payload ?? {},
    status: 'PENDING',
    createdAt: nowMs,
    retryCount: 0,
    lastError: null,
    ...(awaiting ? { locationWaitUntil: nowMs + LOCATION_WAIT_MS } : {}),
  };

  return db.transaction(
    'rw',
    [db.outbox, db.trips, db.stops, db.tasks, db.meta, db.blobs],
    async () => {
      const ownerUserId = await readOwner(db);
      if (ownerUserId === null) {
        throw new Error('NO_OWNER');
      }
      const event: OutboxEvent = { ...entry, ownerUserId };
      await db.outbox.add(event);
      if (input.blobs && input.blobs.length > 0) {
        await db.blobs.bulkAdd(input.blobs);
      }
      if (localMutation) {
        await localMutation();
      }
      return event;
    },
  );
}

/** Gắn toạ độ vừa lấy được (`null`: không có) và cho phép gửi. Sự kiện đã gửi đi rồi thì thôi. */
export async function attachLocation(
  db: TmsDriverDb,
  eventId: string,
  location: DriverEventLocationInput | null,
): Promise<void> {
  await db.outbox
    .where('eventId')
    .equals(eventId)
    .modify((ev) => {
      ev.location = location;
      delete ev.locationWaitUntil;
    });
}

/** Người đang dùng máy còn việc trên máy, kể cả việc bị từ chối. */
export async function hasPendingOutbox(db: TmsDriverDb): Promise<boolean> {
  return (await eventsOf(db, await readOwner(db))).length > 0;
}

/** Số việc trên máy không phải của người đang dùng máy. */
export async function countForeignEvents(db: TmsDriverDb): Promise<number> {
  const own = await eventsOf(db, await readOwner(db));
  return (await db.outbox.count()) - own.length;
}

export async function isPendingOverdue(
  db: TmsDriverDb,
  warnMinutes: number,
  nowMs: number = Date.now(),
): Promise<boolean> {
  const pending = await eventsOf(db, await readOwner(db), ['PENDING']);
  return pending.some((ev) => nowMs - ev.createdAt >= warnMinutes * 60_000);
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
