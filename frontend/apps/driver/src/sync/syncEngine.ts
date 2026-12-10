import { ApiError } from '@tms/api-client';
import {
  type DriverClientLogEntry,
  type DriverEventItemPayload,
  type DriverEventsBatchOutcome,
  type DriverTripsPage,
  fetchDriverTrips,
  putToPresignedUrl,
  requestDriverUpload,
  sendClientLogs,
  sendEventsBatch,
} from '../api/driverApi.js';
import {
  getOrCreateDbDeviceId,
  type LocalBlob,
  type OutboxEvent,
  type TmsDriverDb,
} from '../db/driverDb.js';
import { DRIVER_APP_VERSION } from '../pwa/deviceIdentity.js';
import { applyTripsPage, TRIPS_CURSOR_KEY } from '../trips/tripStore.js';

export const SYNC_BATCH_SIZE = 50;
export const SYNC_INTERVAL_MS = 20_000;
const LOCK_NAME = 'tms-driver-sync';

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

/** Xin URL ký sẵn rồi PUT ảnh lên S3 đúng khoá đã định (tab 5 § Ảnh và chữ ký). */
export async function uploadBlobToS3(blob: LocalBlob): Promise<string> {
  if (
    !blob.s3Key ||
    !blob.sha256 ||
    (blob.mimeType !== 'image/jpeg' && blob.mimeType !== 'image/png')
  ) {
    throw new Error('BLOB_NOT_UPLOADABLE');
  }
  const presigned = await requestDriverUpload({
    key: blob.s3Key,
    contentType: blob.mimeType,
    contentLength: blob.data.size,
    sha256: blob.sha256,
  });
  await putToPresignedUrl(presigned, blob.data);
  return presigned.key;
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

/** Không đổi trạng thái chuyến nên gửi trước được dù hàng chờ đang kẹt ảnh. */
const OVERTAKING_TYPES = new Set(['SOS_RAISED', 'LOCATION_SAMPLES']);

/**
 * Bộ đồng bộ offline-first của ứng dụng tài xế (tab 5):
 * - Khóa Web Locks API để tránh chạy song song giữa nhiều tab.
 * - Gửi từng lô ≤ 50 sự kiện đúng thứ tự deviceTime; sự kiện còn chờ ảnh chặn mọi sự kiện sau nó, trừ SOS và vị trí điện thoại.
 * - Xoá APPLIED / APPLIED_WITH_FLAGS / DUPLICATE / CONFLICT; giữ REJECTED và gửi client-logs.
 * - Khi gặp 426 vẫn dọn hàng chờ theo results[] trước khi báo cần cập nhật (Đ-03).
 */
export class DriverSyncEngine {
  private readonly db: TmsDriverDb;
  private readonly transport: SyncTransport;
  private readonly callbacks: SyncCallbacks;
  private inProcessLock = false;
  private timerId: ReturnType<typeof setInterval> | null = null;
  private listenersAttached = false;
  /** Tăng mỗi lần stop(): kết quả của lượt đồng bộ cũ không còn được ghi chuyến. */
  private generation = 0;

  constructor(
    db: TmsDriverDb,
    transport: SyncTransport = defaultTransport,
    callbacks: SyncCallbacks = {},
  ) {
    this.db = db;
    this.transport = transport;
    this.callbacks = callbacks;
  }

  async syncNow(): Promise<SyncRunSummary> {
    if (typeof navigator !== 'undefined' && 'locks' in navigator) {
      const locksApi = navigator.locks;
      if (typeof locksApi.request === 'function') {
        const result = await locksApi.request(LOCK_NAME, { ifAvailable: true }, async (lock) => {
          if (!lock) {
            return { sentCount: 0, removedCount: 0, rejectedCount: 0, upgradeRequired: false };
          }
          return this.runLockedSync();
        });
        return result;
      }
    }

    if (this.inProcessLock) {
      return { sentCount: 0, removedCount: 0, rejectedCount: 0, upgradeRequired: false };
    }
    this.inProcessLock = true;
    try {
      return await this.runLockedSync();
    } finally {
      this.inProcessLock = false;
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
    void this.syncNow();
  };

  private readonly handleVisibility = (): void => {
    if (document.visibilityState === 'visible' && navigator.onLine) {
      void this.syncNow();
    }
  };

  private async runLockedSync(): Promise<SyncRunSummary> {
    const summary: SyncRunSummary = {
      sentCount: 0,
      removedCount: 0,
      rejectedCount: 0,
      upgradeRequired: false,
    };

    this.callbacks.onSyncStateChange?.(true);
    try {
      const deviceId = await getOrCreateDbDeviceId(this.db);

      await this.uploadPendingBlobs();

      // Sự kiện vượt hàng bị từ chối: để lượt sau, không gửi lặp ngay trong lượt này
      const deferredIds = new Set<string>();

      // Gửi từng lô ≤ 50 theo đúng thứ tự deviceTime
      for (;;) {
        const pendingBlobs = await this.db.blobs.where('status').equals('PENDING').toArray();
        const blockedEventIds = new Set(pendingBlobs.map((b) => b.eventId));

        const pendingAll = await this.db.outbox.where('status').equals('PENDING').toArray();
        pendingAll.sort((a, b) => {
          const timeCmp = a.deviceTime.localeCompare(b.deviceTime);
          return timeCmp !== 0 ? timeCmp : a.eventId.localeCompare(b.eventId);
        });

        // Giữ đúng thứ tự: dừng ở sự kiện đầu tiên còn chờ ảnh. SOS và vị trí điện thoại được vượt hàng (Đ-41)
        const firstBlocked = pendingAll.findIndex((ev) => blockedEventIds.has(ev.eventId));
        const inOrder = firstBlocked < 0 ? pendingAll : pendingAll.slice(0, firstBlocked);
        const overtaking = pendingAll
          .slice(inOrder.length)
          .filter(
            (ev) =>
              OVERTAKING_TYPES.has(ev.type) &&
              !blockedEventIds.has(ev.eventId) &&
              !deferredIds.has(ev.eventId),
          );
        const readyBatch = [...inOrder, ...overtaking].slice(0, SYNC_BATCH_SIZE);
        const overtakingIds = new Set(overtaking.map((ev) => ev.eventId));

        if (readyBatch.length === 0) {
          break;
        }

        let outcome: DriverEventsBatchOutcome;
        try {
          outcome = await this.transport.sendEventsBatch(deviceId, readyBatch.map(toPayload));
        } catch (err) {
          this.reportUnauthorized(err);
          // Lỗi mạng hoặc 5xx: tăng retryCount và giữ nguyên hàng chờ để thử lại lần sau
          await this.db.transaction('rw', this.db.outbox, async () => {
            for (const ev of readyBatch) {
              await this.db.outbox.update(ev.eventId, { retryCount: ev.retryCount + 1 });
            }
          });
          return summary;
        }

        summary.sentCount += readyBatch.length;

        const rejectedLogs: DriverClientLogEntry[] = [];
        const eventsById = new Map(readyBatch.map((e) => [e.eventId, e]));

        await this.db.transaction('rw', [this.db.outbox, this.db.blobs, this.db.meta], async () => {
          // Máy chủ không nhận thao tác: bỏ con trỏ để lần kéo này lấy lại đúng trạng thái.
          if (outcome.results.some((r) => r.result === 'CONFLICT' || r.result === 'REJECTED')) {
            await this.db.meta.delete(TRIPS_CURSOR_KEY);
          }
          for (const item of outcome.results) {
            // Vượt hàng mà bị từ chối (ví dụ ca chưa mở vì thao tác trước còn kẹt): giữ để gửi lại
            if (item.result === 'REJECTED' && overtakingIds.has(item.eventId)) {
              deferredIds.add(item.eventId);
              continue;
            }
            if (item.result === 'REJECTED') {
              summary.rejectedCount += 1;
              await this.db.outbox.update(item.eventId, {
                status: 'REJECTED',
                lastError: 'REJECTED_BY_SERVER',
              });
              const original = eventsById.get(item.eventId);
              rejectedLogs.push({
                level: 'ERROR',
                code: 'DRIVER_EVENT_REJECTED',
                message: `Event ${item.eventId} (${original?.type ?? 'UNKNOWN'}) rejected by server`,
                occurredAt: new Date().toISOString(),
                appVersion: original?.appVersion ?? DRIVER_APP_VERSION,
              });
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

        if (rejectedLogs.length > 0) {
          try {
            await this.transport.sendClientLogs(deviceId, rejectedLogs);
          } catch {
            // Không làm hỏng vòng đồng bộ nếu gửi log thất bại
          }
        }

        if (outcome.upgradeRequired) {
          summary.upgradeRequired = true;
          this.callbacks.onUpgradeRequired?.();
          return summary;
        }

        if (readyBatch.length < SYNC_BATCH_SIZE) {
          break;
        }
      }

      // Gửi xong mới kéo, để máy chủ là bản đúng (tab 5)
      try {
        await this.pullTrips();
      } catch (err) {
        this.reportUnauthorized(err);
        // Kéo chuyến lỗi không ảnh hưởng kết quả đẩy outbox
      }

      await this.db.meta.put({ key: 'lastSyncedAt', value: new Date().toISOString() });
      return summary;
    } finally {
      this.callbacks.onSyncStateChange?.(false);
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

  private async uploadPendingBlobs(): Promise<void> {
    if (!this.transport.uploadBlob) {
      return;
    }
    const pending = await this.db.blobs.where('status').equals('PENDING').toArray();
    for (const blob of pending) {
      try {
        const s3Key = await this.transport.uploadBlob(blob);
        await this.db.blobs.update(blob.blobId, { status: 'UPLOADED', s3Key });
      } catch {
        // Giữ PENDING để thử lại ở lần đồng bộ sau
      }
    }
  }
}
