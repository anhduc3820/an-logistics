import { ApiError } from '@tms/api-client';
import {
  type DriverClientLogEntry,
  type DriverEventItemPayload,
  type DriverEventsBatchOutcome,
  type DriverTripsPage,
  fetchDriverTrips,
  sendClientLogs,
  S3UploadError,
  sendEventsBatch,
} from '../api/driverApi.js';
import {
  getOrCreateDbDeviceId,
  type LocalBlob,
  type OutboxEvent,
  type PhotoLossReason,
  type TmsDriverDb,
} from '../db/driverDb.js';
import { releaseWhenPhotosIntact } from '../trips/photoRetake.js';
import { applyTripsPage, TRIPS_CURSOR_KEY } from '../trips/tripStore.js';
import { PhotoLostError, uploadBlobToS3 } from './photoUpload.js';
import {
  classifySyncError,
  clearRetryState,
  isWaiting,
  nextWaitMs,
  readRetryState,
  readSosRetryAt,
  MAX_PROBES,
  type RetryState,
  retryAfterOf,
  shouldIsolate,
  writeRetryState,
  writeSosRetryAt,
} from './syncRetry.js';

export const SYNC_BATCH_SIZE = 50;
export const SYNC_INTERVAL_MS = 20_000;
/** Ảnh bị từ chối mà còn nguyên thì tự gửi lại tối đa mỗi giờ một lần; nút "Đồng bộ ngay" thì gửi luôn. */
const LOST_PHOTO_RETRY_MS = 3_600_000;
const LOCK_NAME = 'tms-driver-sync';
const SOS_LOCK_NAME = 'tms-driver-sos';

export interface SyncTransport {
  sendEventsBatch: (
    deviceId: string,
    events: DriverEventItemPayload[],
  ) => Promise<DriverEventsBatchOutcome>;
  sendClientLogs: (deviceId: string, entries: DriverClientLogEntry[]) => Promise<void>;
  fetchDriverTrips: (since?: string | null) => Promise<DriverTripsPage | null>;
  uploadBlob?: (blob: LocalBlob) => Promise<string>;
}

export interface SyncCallbacks {
  onUpgradeRequired?: () => void;
  onConflict?: (eventId: string) => void;
  onUnauthorized?: () => void;
  onSyncStateChange?: (syncing: boolean) => void;
}

export interface SyncRunSummary {
  sentCount: number;
  removedCount: number;
  rejectedCount: number;
  upgradeRequired: boolean;
}

/**
 * Nút "Đồng bộ ngay" và lúc có mạng lại thì gửi luôn; `auto` (hẹn giờ, mở lại trang, thao tác mới, vị trí) phải
 * theo thời gian chờ sau lỗi.
 */
export type SyncTrigger = 'auto' | 'manual' | 'online';

export interface SyncClock {
  now: () => number;
  random: () => number;
}

const defaultTransport: SyncTransport = {
  sendEventsBatch,
  sendClientLogs,
  fetchDriverTrips,
  uploadBlob: uploadBlobToS3,
};

function toPayload(ev: OutboxEvent): DriverEventItemPayload {
  return {
    eventId: ev.eventId,
    type: ev.type,
    tripId: ev.tripId,
    stopId: ev.stopId,
    stopTaskId: ev.stopTaskId,
    deviceTime: ev.deviceTime,
    location: ev.location,
    appVersion: ev.appVersion,
    payload: ev.payload,
  };
}

const SOS = 'SOS_RAISED';
/** Chỉ những kết quả này mới được xoá sự kiện khỏi máy. */
const FINAL_RESULTS: ReadonlySet<string> = new Set([
  'APPLIED',
  'APPLIED_WITH_FLAGS',
  'DUPLICATE',
  'CONFLICT',
]);
/** Không đổi trạng thái chuyến nên gửi trước được dù hàng chờ đang kẹt ảnh. SOS đi riêng, xem sendSos. */
const OVERTAKING_TYPE = 'LOCATION_SAMPLES';

/**
 * - `DONE`: máy chủ đã nhận.
 * - `RULE`: máy chủ từ chối theo quy tắc (ví dụ ca chưa mở).
 * - `ERROR`: chưa có câu trả lời dùng được; phải gửi lại.
 */
type SosOutcome = 'DONE' | 'RULE' | 'ERROR';

interface SosRun {
  /** Kết quả lần gửi đầu lượt, theo eventId. */
  outcomes: Map<string, SosOutcome>;
  /** Máy chủ đã trả lời ít nhất một SOS: hết sự cố, không phải chờ nữa. */
  answered: boolean;
  /** Phiên hết hạn hoặc phải cập nhật ứng dụng: không chạy tiếp. */
  stop: boolean;
}

const emptySummary = (): SyncRunSummary => ({
  sentCount: 0,
  removedCount: 0,
  rejectedCount: 0,
  upgradeRequired: false,
});

const byDeviceTime = (a: OutboxEvent, b: OutboxEvent) =>
  a.deviceTime.localeCompare(b.deviceTime) || a.eventId.localeCompare(b.eventId);

/** Lý do cách ly: chỉ mã HTTP, không có nội dung sự kiện. */
const reasonOf = (err: unknown) =>
  err instanceof ApiError ? `HTTP_${String(err.status)}` : 'SEND_FAILED';

function hasResultFor(batch: OutboxEvent[], outcome: DriverEventsBatchOutcome): boolean {
  const ids = new Set(batch.map((ev) => ev.eventId));
  return outcome.results.some((r) => ids.has(r.eventId));
}

/**
 * Bộ đồng bộ offline-first của ứng dụng tài xế (tab 5):
 * - Khóa Web Locks API để tránh chạy song song giữa nhiều tab.
 * - Gửi từng lô ≤ 50 sự kiện đúng thứ tự deviceTime; sự kiện còn chờ ảnh chặn mọi sự kiện sau nó, trừ SOS và vị trí điện thoại.
 * - SOS đi trước mọi thứ, một mình trong yêu cầu, và không bị bỏ vì lỗi máy chủ.
 * - Sau lỗi thì chờ lâu dần (tối đa 5 phút) rồi mới tự gửi lại.
 * - Xoá APPLIED / APPLIED_WITH_FLAGS / DUPLICATE / CONFLICT; giữ REJECTED và gửi client-logs.
 * - Lô bị từ chối thì chia nhỏ tới khi tìm ra sự kiện hỏng và cách ly nó; máy chủ hỏng chung thì không cách ly gì.
 * - Khi gặp 426 vẫn dọn hàng chờ theo results[] trước khi báo cần cập nhật (Đ-03).
 */
export class DriverSyncEngine {
  private readonly db: TmsDriverDb;
  private readonly transport: SyncTransport;
  private readonly callbacks: SyncCallbacks;
  private readonly clock: SyncClock;
  private readonly heldLocks = new Set<string>();
  private timerId: ReturnType<typeof setInterval> | null = null;
  private listenersAttached = false;
  /** Tăng mỗi lần stop(): kết quả của lượt đồng bộ cũ không còn được ghi chuyến. */
  private generation = 0;

  constructor(
    db: TmsDriverDb,
    transport: SyncTransport = defaultTransport,
    callbacks: SyncCallbacks = {},
    clock: SyncClock = { now: Date.now, random: Math.random },
  ) {
    this.db = db;
    this.transport = transport;
    this.callbacks = callbacks;
    this.clock = clock;
  }

  async syncNow(trigger: SyncTrigger = 'auto'): Promise<SyncRunSummary> {
    const summary = emptySummary();
    // Khoá riêng: SOS không phải đợi lượt khác đang tải ảnh. Gửi trùng thì máy chủ trả DUPLICATE (BR-15)
    const sos = await this.withLock(SOS_LOCK_NAME, () => this.sendSosFirst(trigger, summary));
    if (sos?.stop) {
      return summary;
    }
    await this.withLock(LOCK_NAME, () => this.runLockedSync(trigger, sos, summary));
    return summary;
  }

  /** Chạy việc nếu khoá đang trống; `null` khi lượt khác đang giữ khoá. */
  private async withLock<T>(name: string, work: () => Promise<T>): Promise<T | null> {
    if (typeof navigator !== 'undefined' && 'locks' in navigator) {
      const locksApi = navigator.locks;
      if (typeof locksApi.request === 'function') {
        return locksApi.request(name, { ifAvailable: true }, async (lock) =>
          lock ? work() : null,
        );
      }
    }

    if (this.heldLocks.has(name)) {
      return null;
    }
    this.heldLocks.add(name);
    try {
      return await work();
    } finally {
      this.heldLocks.delete(name);
    }
  }

  start(): void {
    if (this.listenersAttached || typeof window === 'undefined') {
      return;
    }
    this.listenersAttached = true;
    window.addEventListener('online', this.handleTrigger);
    document.addEventListener('visibilitychange', this.handleVisibility);
    this.timerId = setInterval(() => {
      if (navigator.onLine) {
        void this.syncNow();
      }
    }, SYNC_INTERVAL_MS);
  }

  stop(): void {
    this.generation += 1;
    if (!this.listenersAttached || typeof window === 'undefined') {
      return;
    }
    this.listenersAttached = false;
    window.removeEventListener('online', this.handleTrigger);
    document.removeEventListener('visibilitychange', this.handleVisibility);
    if (this.timerId !== null) {
      clearInterval(this.timerId);
      this.timerId = null;
    }
  }

  private readonly handleTrigger = (): void => {
    void this.syncNow('online');
  };

  private readonly handleVisibility = (): void => {
    if (document.visibilityState === 'visible' && navigator.onLine) {
      void this.syncNow();
    }
  };

  private async pendingEvents(): Promise<OutboxEvent[]> {
    return (await this.db.outbox.where('status').equals('PENDING').toArray()).sort(byDeviceTime);
  }

  /** Mỗi SOS một yêu cầu, trước ảnh và mọi sự kiện khác. SOS chưa gửi lần nào thì không phải chờ. */
  private async sendSosFirst(trigger: SyncTrigger, summary: SyncRunSummary): Promise<SosRun> {
    const run: SosRun = { outcomes: new Map(), answered: false, stop: false };
    const pending = (await this.pendingEvents()).filter((ev) => ev.type === SOS);
    if (pending.length === 0) {
      return run;
    }
    const waiting =
      trigger === 'auto' && isWaiting(await readSosRetryAt(this.db), this.clock.now());
    for (const ev of pending) {
      if (waiting && ev.retryCount > 0) {
        continue;
      }
      const outcome = await this.sendSos(ev, summary);
      if (outcome === null) {
        run.stop = true;
        return run;
      }
      run.outcomes.set(ev.eventId, outcome);
      run.answered ||= outcome !== 'ERROR';
    }
    return run;
  }

  /** Gửi một SOS. `null` khi phiên hết hạn hoặc phải cập nhật ứng dụng. */
  private async sendSos(ev: OutboxEvent, summary: SyncRunSummary): Promise<SosOutcome | null> {
    const deviceId = await getOrCreateDbDeviceId(this.db);
    let outcome: DriverEventsBatchOutcome;
    try {
      outcome = await this.transport.sendEventsBatch(deviceId, [toPayload(ev)]);
    } catch (err) {
      await this.keepSos(ev);
      if (classifySyncError(err) === 'UNAUTHORIZED') {
        this.callbacks.onUnauthorized?.();
        return null;
      }
      return 'ERROR';
    }
    summary.sentCount += 1;
    const item = outcome.results.find((r) => r.eventId === ev.eventId);
    let sos: SosOutcome;
    if (item && FINAL_RESULTS.has(item.result)) {
      await this.applyResults([ev], outcome, new Set(), summary);
      sos = 'DONE';
    } else {
      await this.keepSos(ev);
      sos = item?.result === 'REJECTED' && item.reasonCode !== 'INTERNAL_ERROR' ? 'RULE' : 'ERROR';
    }
    if (outcome.upgradeRequired) {
      summary.upgradeRequired = true;
      this.callbacks.onUpgradeRequired?.();
      return null;
    }
    return sos;
  }

  private async keepSos(ev: OutboxEvent): Promise<void> {
    await this.db.outbox.update(ev.eventId, { retryCount: ev.retryCount + 1 });
    await writeSosRetryAt(this.db, this.clock.now() + nextWaitMs(1, null, this.clock.random));
  }

  /**
   * SOS bị quy tắc từ chối ở đúng chỗ của nó trong hàng chờ là kết quả cuối. Còn sự kiện bắt đầu chuyến trên máy thì
   * chưa: ca mở khi sự kiện đó tới máy chủ.
   */
  private async settleRefusedSos(ev: OutboxEvent, summary: SyncRunSummary): Promise<void> {
    if ((await this.db.outbox.filter((e) => e.type === 'TRIP_STARTED').count()) > 0) {
      return;
    }
    const log = await this.markRejected(ev, summary);
    await this.sendLogs([log]);
  }

  private async runLockedSync(
    trigger: SyncTrigger,
    sos: SosRun | null,
    summary: SyncRunSummary,
  ): Promise<void> {
    const retry = await readRetryState(this.db);
    if (
      trigger === 'auto' &&
      !sos?.answered &&
      retry !== null &&
      isWaiting(retry.until, this.clock.now())
    ) {
      return;
    }

    this.callbacks.onSyncStateChange?.(true);
    try {
      const deviceId = await getOrCreateDbDeviceId(this.db);

      const photoError = await this.uploadPhotos(trigger);

      // Để lượt sau, không gửi lặp ngay trong lượt này
      const skippedIds = new Set<string>();
      let answered = false;
      // Tìm sự kiện hỏng: lô nhỏ dần, sự kiện lỗi khi đi một mình chỉ bị cách ly khi máy chủ có trả lời lô khác
      let batchSize = SYNC_BATCH_SIZE;
      // Máy chủ đã trả lời kể từ lần cách ly gần nhất; chưa thì có thể nó vừa hỏng chung, phải thử lại từ đầu
      let healthy = false;
      let isolating = false;
      let probes: { ev: OutboxEvent; err: unknown }[] = [];

      // Gửi từng lô ≤ 50 theo đúng thứ tự deviceTime
      for (;;) {
        const pendingBlobs = await this.db.blobs.where('status').equals('PENDING').toArray();
        const blockedEventIds = new Set(pendingBlobs.map((b) => b.eventId));
        const pendingAll = (await this.pendingEvents()).filter((ev) => !skippedIds.has(ev.eventId));

        // Giữ đúng thứ tự: dừng ở sự kiện đầu tiên còn chờ ảnh. Vị trí điện thoại được vượt hàng (Đ-41)
        const firstBlocked = pendingAll.findIndex((ev) => blockedEventIds.has(ev.eventId));
        const inOrder = firstBlocked < 0 ? pendingAll : pendingAll.slice(0, firstBlocked);
        const overtaking = pendingAll
          .slice(inOrder.length)
          .filter((ev) => ev.type === OVERTAKING_TYPE && !blockedEventIds.has(ev.eventId));
        const overtakingIds = new Set(overtaking.map((ev) => ev.eventId));

        // SOS không đi chung lô: lô dừng ngay trước nó, rồi gửi lại nó một mình đúng chỗ
        const sosAt = inOrder.findIndex((ev) => ev.type === SOS);
        const next = inOrder[0];
        if (sosAt === 0 && next) {
          // Chưa gửi gì từ đầu lượt thì kết quả vừa có vẫn đúng, khỏi gửi lại
          const known = answered ? undefined : sos?.outcomes.get(next.eventId);
          const outcome = known ?? (await this.sendSos(next, summary));
          if (outcome === null) {
            return;
          }
          if (outcome === 'RULE') {
            await this.settleRefusedSos(next, summary);
          }
          skippedIds.add(next.eventId);
          continue;
        }
        const candidates = sosAt > 0 ? inOrder.slice(0, sosAt) : [...inOrder, ...overtaking];
        if (
          !isolating &&
          shouldIsolate(await readRetryState(this.db), candidates[0]?.eventId, this.clock.now())
        ) {
          isolating = true;
          batchSize = 1;
        }
        const readyBatch = candidates.slice(0, batchSize);

        if (readyBatch.length === 0) {
          break;
        }

        let outcome: DriverEventsBatchOutcome;
        try {
          outcome = await this.transport.sendEventsBatch(deviceId, readyBatch.map(toPayload));
        } catch (err) {
          const kind = classifySyncError(err);
          const single = readyBatch.length === 1 ? readyBatch[0] : undefined;
          if (kind !== 'REFUSED' && !(kind === 'SERVER_ERROR' && isolating)) {
            await this.keepAfterError(err, readyBatch, isolating);
            return;
          }
          isolating = true;
          if (!single) {
            batchSize = healthy ? Math.ceil(readyBatch.length / 2) : 1;
          } else if (healthy) {
            await this.quarantine(single, reasonOf(err));
            healthy = false;
            batchSize = SYNC_BATCH_SIZE;
          } else {
            probes.push({ ev: single, err });
            skippedIds.add(single.eventId);
            batchSize = 1;
            if (probes.length === MAX_PROBES) {
              break;
            }
          }
          continue;
        }

        if (!outcome.upgradeRequired && !hasResultFor(readyBatch, outcome)) {
          await this.waitAfter(null);
          return;
        }
        answered = true;
        healthy = true;
        for (const probe of probes) {
          await this.quarantine(probe.ev, reasonOf(probe.err));
        }
        if (probes.length > 0) {
          batchSize = SYNC_BATCH_SIZE;
          probes = [];
        }
        await clearRetryState(this.db);
        summary.sentCount += readyBatch.length;
        const deferred = await this.applyResults(readyBatch, outcome, overtakingIds, summary);
        deferred.forEach((id) => skippedIds.add(id));

        if (outcome.upgradeRequired) {
          summary.upgradeRequired = true;
          this.callbacks.onUpgradeRequired?.();
          return;
        }
      }

      const lastProbe = probes.at(-1);
      if (lastProbe) {
        // Không lô nào được trả lời: máy chủ hỏng chung, mọi sự kiện vẫn chờ
        await this.keepAfterError(
          lastProbe.err,
          probes.map((p) => p.ev),
          true,
        );
        return;
      }

      // Chỉ có ảnh lỗi và không gửi được gì: cũng phải giãn ra, không tải lại ảnh mỗi 20 giây
      if (photoError !== null && !answered) {
        await this.waitAfter(photoError);
      }

      // Gửi xong mới kéo, để máy chủ là bản đúng (tab 5)
      try {
        await this.pullTrips();
      } catch (err) {
        this.reportUnauthorized(err);
        // Kéo chuyến lỗi không ảnh hưởng kết quả đẩy outbox
      }

      await this.db.meta.put({ key: 'lastSyncedAt', value: new Date().toISOString() });
    } finally {
      this.callbacks.onSyncStateChange?.(false);
    }
  }

  private async waitAfter(err: unknown, change: Partial<RetryState> = {}): Promise<void> {
    const previous = await readRetryState(this.db);
    const attempt = (previous?.attempt ?? 0) + 1;
    const wait = nextWaitMs(attempt, retryAfterOf(err), this.clock.random);
    await writeRetryState(this.db, {
      ...previous,
      ...change,
      attempt,
      until: this.clock.now() + wait,
    });
  }

  /** Giữ nguyên hàng chờ để gửi lại sau thời gian chờ. */
  private async keepAfterError(
    err: unknown,
    batch: OutboxEvent[],
    isolated: boolean,
  ): Promise<void> {
    this.reportUnauthorized(err);
    await this.db.transaction('rw', this.db.outbox, async () => {
      for (const ev of batch) {
        await this.db.outbox.update(ev.eventId, { retryCount: ev.retryCount + 1 });
      }
    });
    const kind = classifySyncError(err);
    if (kind === 'UNAUTHORIZED') {
      return;
    }
    const state = await readRetryState(this.db);
    const headId = batch[0]?.eventId;
    const previousErrors = state?.headId === headId ? (state?.headErrors ?? 0) : 0;
    await this.waitAfter(err, {
      ...(kind === 'SERVER_ERROR' ? { headId, headErrors: previousErrors + 1 } : {}),
      ...(isolated && kind === 'SERVER_ERROR' ? { isolatedAt: this.clock.now() } : {}),
    });
  }

  private async markPhotoLost(blob: LocalBlob, reason: PhotoLossReason): Promise<void> {
    await this.db.transaction('rw', this.db.outbox, this.db.blobs, async () => {
      // Tài xế có thể vừa chụp lại: ảnh cũ không còn thì sự kiện cũng không còn thiếu nó
      const updated = await this.db.blobs.update(blob.blobId, {
        status: 'FAILED',
        failReason: reason,
        failedAt: this.clock.now(),
      });
      if (updated > 0) {
        await this.db.outbox.update(blob.eventId, { status: 'QUARANTINED', lastError: reason });
      }
    });
  }

  private async markPhotoUploaded(blob: LocalBlob, s3Key: string): Promise<void> {
    await this.db.transaction('rw', this.db.outbox, this.db.blobs, async () => {
      const updated = await this.db.blobs.update(blob.blobId, { status: 'UPLOADED', s3Key });
      if (updated > 0 && blob.status === 'FAILED') {
        await releaseWhenPhotosIntact(this.db, blob.eventId);
      }
    });
  }

  private async quarantine(ev: OutboxEvent, reason: string): Promise<void> {
    await this.db.outbox.update(ev.eventId, { status: 'QUARANTINED', lastError: reason });
  }

  /** Áp kết quả từng sự kiện vào hàng chờ; trả về các sự kiện vượt hàng bị từ chối, giữ để gửi lại. */
  private async applyResults(
    batch: OutboxEvent[],
    outcome: DriverEventsBatchOutcome,
    overtakingIds: ReadonlySet<string>,
    summary: SyncRunSummary,
  ): Promise<string[]> {
    const deferred: string[] = [];
    const rejectedLogs: DriverClientLogEntry[] = [];
    const eventsById = new Map(batch.map((e) => [e.eventId, e]));

    await this.db.transaction('rw', [this.db.outbox, this.db.blobs, this.db.meta], async () => {
      // Máy chủ không nhận thao tác: bỏ con trỏ để lần kéo này lấy lại đúng trạng thái.
      if (outcome.results.some((r) => r.result === 'CONFLICT' || r.result === 'REJECTED')) {
        await this.db.meta.delete(TRIPS_CURSOR_KEY);
      }
      for (const item of outcome.results) {
        const original = eventsById.get(item.eventId);
        if (!original) {
          continue;
        }
        if (item.result === 'REJECTED') {
          // Vượt hàng mà bị từ chối (ví dụ ca chưa mở vì thao tác trước còn kẹt): giữ để gửi lại
          if (overtakingIds.has(item.eventId)) {
            deferred.push(item.eventId);
            continue;
          }
          rejectedLogs.push(await this.markRejected(original, summary));
        } else if (!FINAL_RESULTS.has(item.result)) {
          await this.quarantine(original, 'UNKNOWN_RESULT');
        } else {
          summary.removedCount += 1;
          await this.db.outbox.delete(item.eventId);
          await this.db.blobs.where('eventId').equals(item.eventId).delete();
          if (item.result === 'CONFLICT') {
            this.callbacks.onConflict?.(item.eventId);
          }
        }
      }
    });

    await this.sendLogs(rejectedLogs);
    return deferred;
  }

  private async markRejected(
    ev: OutboxEvent,
    summary: SyncRunSummary,
  ): Promise<DriverClientLogEntry> {
    summary.rejectedCount += 1;
    await this.db.outbox.update(ev.eventId, {
      status: 'REJECTED',
      lastError: 'REJECTED_BY_SERVER',
    });
    return {
      level: 'ERROR',
      code: 'DRIVER_EVENT_REJECTED',
      message: `Event ${ev.eventId} (${ev.type}) rejected by server`,
      occurredAt: new Date().toISOString(),
      appVersion: ev.appVersion,
    };
  }

  private async sendLogs(entries: DriverClientLogEntry[]): Promise<void> {
    if (entries.length === 0) {
      return;
    }
    try {
      await this.transport.sendClientLogs(await getOrCreateDbDeviceId(this.db), entries);
    } catch {
      // Không làm hỏng vòng đồng bộ nếu gửi log thất bại
    }
  }

  private reportUnauthorized(err: unknown): void {
    if (err instanceof ApiError && err.status === 401) {
      this.callbacks.onUnauthorized?.();
    }
  }

  private async pullTrips(): Promise<void> {
    const generation = this.generation;
    const isStale = () => generation !== this.generation;
    const cursor = (await this.db.meta.get(TRIPS_CURSOR_KEY))?.value ?? null;
    const page = await this.transport.fetchDriverTrips(cursor);
    if (page && (await applyTripsPage(this.db, page, isStale)) && cursor !== null) {
      const full = await this.transport.fetchDriverTrips(null);
      if (full) {
        await applyTripsPage(this.db, full, isStale);
      }
    }
  }

  /**
   * Tải ảnh còn chờ, rồi thử lại ảnh từng bị từ chối. Trả về lỗi tạm thời gần nhất của ảnh còn chờ, null khi không có.
   * Ảnh bị từ chối hoặc hỏng thì cách ly sự kiện của nó để các sự kiện sau vẫn được gửi; lỗi khi thử lại nó cũng không
   * bắt các sự kiện khác phải chờ.
   */
  private async uploadPhotos(trigger: SyncTrigger): Promise<unknown> {
    let lastError: unknown = null;
    if (!this.transport.uploadBlob) {
      return lastError;
    }
    const pending = await this.db.blobs.where('status').equals('PENDING').toArray();
    const refused = (await this.db.blobs.where('status').equals('FAILED').toArray()).filter(
      (blob) =>
        blob.failReason !== 'PHOTO_UNREADABLE' &&
        (trigger === 'manual' ||
          Math.abs(this.clock.now() - (blob.failedAt ?? 0)) >= LOST_PHOTO_RETRY_MS),
    );
    for (const blob of [...pending, ...refused]) {
      try {
        await this.markPhotoUploaded(blob, await this.transport.uploadBlob(blob));
      } catch (err) {
        if (err instanceof PhotoLostError) {
          await this.markPhotoLost(blob, err.reason);
          continue;
        }
        const unreachable = !(err instanceof ApiError || err instanceof S3UploadError);
        if (blob.status === 'FAILED') {
          await this.postponeRefused(unreachable ? refused.slice(refused.indexOf(blob)) : [blob]);
        } else {
          // Giữ nguyên trạng thái để thử lại ở lần đồng bộ sau
          lastError = err;
        }
        if (unreachable) {
          // Mất mạng hoặc quá thời hạn: ảnh sau cũng vậy, đừng bắt các sự kiện chờ thêm
          break;
        }
      }
    }
    return lastError;
  }

  /** Tính lại giờ thử tự động từ lúc này. */
  private async postponeRefused(blobs: LocalBlob[]): Promise<void> {
    await this.db.blobs
      .where('blobId')
      .anyOf(blobs.map((b) => b.blobId))
      .modify({ failedAt: this.clock.now() });
  }
}
