import { ApiError } from '@tms/api-client';
import {
  type DriverClientLogEntry,
  type DriverEventItemPayload,
  type DriverEventsBatchOutcome,
  type DriverTripsPage,
  fetchDriverTrips,
  reportUndeliverable,
  sendClientLogs,
  S3UploadError,
  sendEventsBatch,
  type UndeliverableEventPayload,
} from '../api/driverApi.js';
import {
  adoptOwnerlessEvents,
  blobsOf,
  eventsOf,
  getOrCreateDbDeviceId,
  isAwaitingLocation,
  type LocalBlob,
  type OutboxEvent,
  OWNER_UNKNOWN,
  ownerlessEvents,
  type PhotoLossReason,
  readSessionOwner,
  type TmsDriverDb,
} from '../db/driverDb.js';
import { isPhotoLoss, releaseWhenPhotosIntact } from '../trips/photoRetake.js';
import { applyTripsPage, TRIPS_CURSOR_KEY } from '../trips/tripStore.js';
import {
  dropLocationSamples,
  LOCATION_SAMPLES,
  type LogoutCheck,
  NOT_ACCEPTED,
  reasonOfError,
  reasonOfEvent,
  settleHandedOver,
  toUndeliverable,
} from './handover.js';
import { PhotoLostError, uploadBlobToS3 } from './photoUpload.js';
import {
  classifySyncError,
  clearRetryState,
  isWaiting,
  MAX_WAIT_MS,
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
  /** Trả về những mã văn phòng đã giữ. */
  reportUndeliverable?: (
    deviceId: string,
    events: UndeliverableEventPayload[],
  ) => Promise<string[]>;
}

export interface SyncCallbacks {
  onUpgradeRequired?: () => void;
  onConflict?: (eventId: string) => void;
  onUnauthorized?: () => void;
  /** Tài khoản phải đổi mật khẩu trước (Đ-67). */
  onPasswordChangeRequired?: () => void;
  onSyncStateChange?: (syncing: boolean) => void;
  /** Văn phòng vừa giữ bấy nhiêu việc máy chủ không nhận. */
  onHandedOver?: (count: number) => void;
}

export interface SyncRunSummary {
  sentCount: number;
  removedCount: number;
  rejectedCount: number;
  upgradeRequired: boolean;
}

/**
 * Nút "Đồng bộ ngay" và lúc có mạng lại thì gửi luôn; `auto` (hẹn giờ, mở lại trang, thao tác mới, vị trí) phải
 * theo thời gian chờ sau lỗi. `logout` làm như `manual`, đợi lượt đang chạy và tách sự kiện hỏng ngay ở lỗi đầu tiên.
 */
export type SyncTrigger = 'auto' | 'manual' | 'online';
type RunTrigger = SyncTrigger | 'logout';

export interface SyncClock {
  now: () => number;
  random: () => number;
}

const defaultTransport: SyncTransport = {
  sendEventsBatch,
  sendClientLogs,
  fetchDriverTrips,
  uploadBlob: uploadBlobToS3,
  reportUndeliverable,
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
const OVERTAKING_TYPE = LOCATION_SAMPLES;

/**
 * - `DONE`: máy chủ đã nhận.
 * - `RULE`: máy chủ từ chối theo quy tắc (ví dụ ca chưa mở).
 * - `ERROR`: chưa có câu trả lời dùng được; phải gửi lại.
 */
type SosOutcome = 'DONE' | 'RULE' | 'ERROR';

/** Phiên kết thúc hoặc đổi người giữa lượt: bỏ lượt, không gửi và không ghi gì thêm. */
class SessionChangedError extends Error {}

/** Một lượt đồng bộ thuộc về đúng một tài xế, từ đầu đến cuối. */
interface OwnedRun {
  owner: string;
  /** Kiểm tra người đăng nhập trước mỗi yêu cầu. */
  transport: SyncTransport;
  summary: SyncRunSummary;
  /** Có việc cần thiết chưa xong vì mạng, máy chủ hoặc kho ảnh lỗi tạm thời. */
  temporary: boolean;
  unauthorized: boolean;
  /** Có yêu cầu nhận 426. */
  upgrade: boolean;
  /** Máy chủ cũ, chưa có đường bàn giao. */
  unsupported: boolean;
  /** SOS đã thử gửi trong lượt này. */
  triedSos: Set<string>;
  /** Ảnh không xin được địa chỉ vì máy chủ lỗi: lúc đăng xuất phải hỏi tài xế có bỏ không. */
  photoErrors: LocalBlob[];
  logout: { giveUpPhotos: boolean; check: LogoutCheck } | null;
}

interface QueueResult {
  /** Đã đi hết hàng chờ; false khi dừng giữa chừng vì lỗi. */
  finished: boolean;
  answered: boolean;
}

/** Máy chủ trả lời lô mà không có kết quả nào của lô đó. */
class NoResultError extends Error {}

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

function hasResultFor(batch: OutboxEvent[], outcome: DriverEventsBatchOutcome): boolean {
  const ids = new Set(batch.map((ev) => ev.eventId));
  return outcome.results.some((r) => ids.has(r.eventId));
}

/**
 * Bộ đồng bộ offline-first của ứng dụng tài xế (tab 5):
 * - Khóa Web Locks API để tránh chạy song song giữa nhiều tab.
 * - Gửi từng lô ≤ 50 sự kiện đúng thứ tự deviceTime; sự kiện còn chờ ảnh hoặc toạ độ chặn mọi sự kiện sau nó, trừ SOS và vị trí điện thoại.
 * - SOS đi trước mọi thứ, một mình trong yêu cầu, và không bị bỏ vì lỗi máy chủ.
 * - Sau lỗi thì chờ lâu dần (tối đa 5 phút) rồi mới tự gửi lại.
 * - Xoá APPLIED / APPLIED_WITH_FLAGS / DUPLICATE / CONFLICT; giữ REJECTED và gửi client-logs.
 * - Lô bị từ chối thì chia nhỏ tới khi tìm ra sự kiện hỏng và cách ly nó; máy chủ hỏng chung thì không cách ly gì.
 * - Chỉ gửi việc của người đang đăng nhập; đổi người giữa lượt thì dừng (EP-004).
 * - Việc bị từ chối hoặc cách ly được bàn giao cho văn phòng; chỉ xoá những mã văn phòng xác nhận (Đ-62).
 * - Khi gặp 426 vẫn dọn hàng chờ theo results[] trước khi báo cần cập nhật (Đ-03).
 */
export class DriverSyncEngine {
  private readonly db: TmsDriverDb;
  private readonly transport: SyncTransport;
  private readonly callbacks: SyncCallbacks;
  private readonly clock: SyncClock;
  private readonly heldLocks = new Map<string, Promise<unknown>>();
  /** Việc máy chủ từ chối kể từ khi mở ứng dụng; hàng chờ có thể không còn vì đã bàn giao. */
  private readonly refusedIds = new Set<string>();
  /** Bàn giao lỗi thì lượt tự động chờ tới lúc này mới thử lại. */
  private handoverRetryAt = 0;
  /** Như trên, cho việc không rõ của ai. */
  private ownerlessRetryAt = 0;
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
    const owner = await readSessionOwner(this.db);
    if (owner === null) {
      return emptySummary();
    }
    const run = this.newRun(owner);
    await this.execute(run, trigger, false);
    return run.summary;
  }

  /** Như `syncNow`, nhưng đợi lượt đang chạy xong rồi mới chạy, để biết chắc kết quả của việc vừa ghi. */
  async syncAndWait(): Promise<void> {
    const owner = await readSessionOwner(this.db);
    if (owner !== null) {
      await this.execute(this.newRun(owner), 'auto', true);
    }
  }

  wasRefused(eventId: string): boolean {
    return this.refusedIds.has(eventId);
  }

  /** Một lượt gửi trước khi đăng xuất, đi hết hàng chờ và bàn giao phần máy chủ không nhận. */
  async syncForLogout(giveUpPhotos: boolean): Promise<LogoutCheck> {
    const owner = await readSessionOwner(this.db);
    if (owner === null) {
      this.callbacks.onUnauthorized?.();
      return { state: 'STOPPED' };
    }
    await adoptOwnerlessEvents(this.db);
    if ((await eventsOf(this.db, owner)).length === 0) {
      return { state: 'READY', left: 0, sos: false };
    }
    const logout: OwnedRun['logout'] = { giveUpPhotos, check: { state: 'STOPPED' } };
    await this.execute(this.newRun(owner, logout), 'logout', true);
    return logout.check;
  }

  /**
   * Màn hình "cần cập nhật" không dừng SOS (EP-004-V26): gửi SOS còn trên máy tới khi máy chủ nhận hoặc văn phòng xác
   * nhận. Không gửi gì khác.
   */
  async sendWaitingSos(): Promise<void> {
    const owner = await readSessionOwner(this.db);
    if (owner === null) {
      return;
    }
    const run = this.newRun(owner);
    await this.untilSessionChanges(async () => {
      await this.withLock(SOS_LOCK_NAME, false, async () => {
        const waiting = (await eventsOf(this.db, owner, ['PENDING', 'REJECTED']))
          .filter((ev) => ev.type === SOS && ev.reportedAt === undefined)
          .sort(byDeviceTime);
        for (const ev of waiting) {
          if (ev.status === 'PENDING') {
            await this.sendSos(run, ev);
          } else {
            await this.reportSos(run, ev, reasonOfEvent(ev));
          }
          if (run.unauthorized) {
            return;
          }
        }
      });
    });
  }

  private newRun(owner: string, logout: OwnedRun['logout'] = null): OwnedRun {
    const run: OwnedRun = {
      owner,
      transport: this.transport,
      summary: emptySummary(),
      temporary: false,
      unauthorized: false,
      upgrade: false,
      unsupported: false,
      triedSos: new Set(),
      photoErrors: [],
      logout,
    };
    run.transport = this.transportFor(run);
    return run;
  }

  /** Đổi người giữa lượt thì bỏ lượt, không coi là lỗi. */
  private async untilSessionChanges(work: () => Promise<void>): Promise<void> {
    try {
      await work();
    } catch (err) {
      if (!(err instanceof SessionChangedError)) {
        throw err;
      }
    }
  }

  private async execute(run: OwnedRun, trigger: RunTrigger, wait: boolean): Promise<void> {
    await adoptOwnerlessEvents(this.db);
    await this.untilSessionChanges(async () => {
      // Khoá riêng: SOS không phải đợi lượt khác đang tải ảnh. Gửi trùng thì máy chủ trả DUPLICATE (BR-15)
      const sos = await this.withLock(SOS_LOCK_NAME, wait, () => this.sendSosFirst(run, trigger));
      if (sos?.stop) {
        return;
      }
      await this.withLock(LOCK_NAME, wait, () => this.runLockedSync(run, trigger, sos));
    });
  }

  private async assertOwner(owner: string): Promise<void> {
    if ((await readSessionOwner(this.db)) !== owner) {
      throw new SessionChangedError();
    }
  }

  /** Lỗi của yêu cầu cũ (ví dụ 401) không được tính cho người vừa đăng nhập, nên kiểm cả khi lỗi. */
  private transportFor(run: OwnedRun): SyncTransport {
    const { owner } = run;
    const guard =
      <A extends unknown[], R>(call: (...args: A) => Promise<R>) =>
      async (...args: A): Promise<R> => {
        await this.assertOwner(owner);
        try {
          return await call(...args);
        } catch (err) {
          await this.assertOwner(owner);
          if (classifySyncError(err) === 'UPGRADE') {
            run.upgrade = true;
          }
          throw err;
        }
      };
    const { sendEventsBatch: send, sendClientLogs: log, fetchDriverTrips: pull } = this.transport;
    const { uploadBlob, reportUndeliverable: report } = this.transport;
    return {
      sendEventsBatch: guard(send),
      sendClientLogs: guard(log),
      fetchDriverTrips: guard(pull),
      ...(uploadBlob ? { uploadBlob: guard(uploadBlob) } : {}),
      ...(report ? { reportUndeliverable: guard(report) } : {}),
    };
  }

  /** Chạy việc nếu khoá đang trống; `null` khi lượt khác đang giữ khoá và không đợi. */
  private async withLock<T>(
    name: string,
    wait: boolean,
    work: () => Promise<T>,
  ): Promise<T | null> {
    if (typeof navigator !== 'undefined' && 'locks' in navigator) {
      const locksApi = navigator.locks;
      if (typeof locksApi.request === 'function') {
        return locksApi.request(name, wait ? {} : { ifAvailable: true }, async (lock) =>
          lock ? work() : null,
        );
      }
    }

    for (let held = this.heldLocks.get(name); held; held = this.heldLocks.get(name)) {
      if (!wait) {
        return null;
      }
      await held.catch(() => undefined);
    }
    const running = work();
    this.heldLocks.set(name, running);
    try {
      return await running;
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
    this.handoverRetryAt = 0;
    this.ownerlessRetryAt = 0;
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

  private async pendingEvents(owner: string): Promise<OutboxEvent[]> {
    return (await eventsOf(this.db, owner, ['PENDING'])).sort(byDeviceTime);
  }

  /** Mỗi SOS một yêu cầu, trước ảnh và mọi sự kiện khác. SOS chưa gửi lần nào thì không phải chờ. */
  private async sendSosFirst(run: OwnedRun, trigger: RunTrigger): Promise<SosRun> {
    const sos: SosRun = { outcomes: new Map(), answered: false, stop: false };
    const pending = (await this.pendingEvents(run.owner)).filter((ev) => ev.type === SOS);
    if (pending.length === 0) {
      return sos;
    }
    const waiting =
      trigger === 'auto' && isWaiting(await readSosRetryAt(this.db), this.clock.now());
    for (const ev of pending) {
      if (waiting && ev.retryCount > 0) {
        continue;
      }
      const outcome = await this.sendSos(run, ev);
      if (run.unauthorized) {
        sos.stop = true;
        return sos;
      }
      if (outcome !== null) {
        sos.outcomes.set(ev.eventId, outcome);
        sos.answered ||= outcome !== 'ERROR';
      }
    }
    if (run.upgrade) {
      await this.finishUpgrade(run);
      sos.stop = true;
    }
    return sos;
  }

  /**
   * Gửi một SOS. Máy chủ trả lời mà không nhận, vì bất kỳ lý do gì, thì báo văn phòng ngay (EP-004-V22). `null` khi phiên
   * hết hạn hoặc phải cập nhật ứng dụng.
   */
  private async sendSos(run: OwnedRun, ev: OutboxEvent): Promise<SosOutcome | null> {
    run.triedSos.add(ev.eventId);
    const deviceId = await getOrCreateDbDeviceId(this.db);
    let outcome: DriverEventsBatchOutcome;
    try {
      outcome = await run.transport.sendEventsBatch(deviceId, [toPayload(ev)]);
    } catch (err) {
      if (err instanceof SessionChangedError) {
        throw err;
      }
      await this.keepSos(ev);
      const kind = classifySyncError(err);
      if (kind === 'TRANSIENT' || kind === 'UNAUTHORIZED') {
        this.noteFailure(run, err);
      } else {
        await this.reportSos(run, ev, reasonOfError(err));
      }
      return kind === 'UPGRADE' || run.unauthorized ? null : 'ERROR';
    }
    run.summary.sentCount += 1;
    const item = outcome.results.find((r) => r.eventId === ev.eventId);
    let sos: SosOutcome;
    if (item && FINAL_RESULTS.has(item.result)) {
      await this.applyResults(run, [ev], outcome, new Set());
      sos = 'DONE';
    } else {
      await this.keepSos(ev);
      await this.reportSos(run, ev, item ? (item.reasonCode ?? item.result) : 'NO_RESULT');
      sos = item?.result === 'REJECTED' && item.reasonCode !== 'INTERNAL_ERROR' ? 'RULE' : 'ERROR';
      if (sos === 'RULE' && item?.reasonCode) {
        await this.db.outbox.update(ev.eventId, { reasonCode: item.reasonCode });
      }
    }
    run.upgrade ||= outcome.upgradeRequired;
    return outcome.upgradeRequired || run.unauthorized ? null : sos;
  }

  /** SOS ở lại máy và vẫn được gửi tiếp; đánh dấu để không báo hai lần. */
  private async reportSos(run: OwnedRun, ev: OutboxEvent, reason: string): Promise<void> {
    if (ev.reportedAt !== undefined) {
      return;
    }
    if ((await this.report(run, [{ ev, reason }])).size > 0) {
      await this.db.outbox.update(ev.eventId, { reportedAt: this.clock.now() });
    }
  }

  /** Trước khi hiện màn hình "cần cập nhật", mọi SOS còn chờ phải được thử một lần. */
  private async finishUpgrade(run: OwnedRun): Promise<void> {
    for (const ev of await this.pendingEvents(run.owner)) {
      if (ev.type === SOS && !run.triedSos.has(ev.eventId)) {
        await this.sendSos(run, ev);
        if (run.unauthorized) {
          return;
        }
      }
    }
    run.summary.upgradeRequired = true;
    this.callbacks.onUpgradeRequired?.();
  }

  private async keepSos(ev: OutboxEvent): Promise<void> {
    await this.db.outbox.update(ev.eventId, { retryCount: ev.retryCount + 1 });
    await writeSosRetryAt(this.db, this.clock.now() + nextWaitMs(1, null, this.clock.random));
  }

  /**
   * SOS bị quy tắc từ chối ở đúng chỗ của nó trong hàng chờ là kết quả cuối. Còn sự kiện bắt đầu chuyến trên máy thì
   * chưa: ca mở khi sự kiện đó tới máy chủ.
   */
  private async settleRefusedSos(run: OwnedRun, ev: OutboxEvent): Promise<void> {
    if ((await eventsOf(this.db, run.owner)).some((e) => e.type === 'TRIP_STARTED')) {
      return;
    }
    const log = await this.markRejected(ev, ev.reasonCode ?? null, run.summary);
    await this.sendLogs(run, [log]);
  }

  private async runLockedSync(
    run: OwnedRun,
    trigger: RunTrigger,
    sos: SosRun | null,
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
      const photoError = await this.uploadPhotos(run, trigger);
      const queue = run.unauthorized
        ? { finished: false, answered: false }
        : await this.drainQueue(run, sos);
      if (run.unauthorized) {
        return;
      }
      if (run.upgrade) {
        await this.finishUpgrade(run);
        return;
      }
      // Chỉ có ảnh lỗi và không gửi được gì: cũng phải giãn ra, không tải lại ảnh mỗi 20 giây
      if (photoError !== null && queue.finished && !queue.answered) {
        await this.waitAfter(photoError);
      }
      // Trước khi kéo chuyến, để việc vừa bàn giao không hiện lại như chưa làm
      if (queue.finished || !run.temporary) {
        await this.handOverFailed(run, trigger);
      }
      if (run.logout) {
        await this.settleLogout(run, run.logout);
        return;
      }
      if (queue.finished) {
        await this.handOverOwnerless(run, trigger);
      }
      await this.finishRun(run, queue.finished);
    } finally {
      this.callbacks.onSyncStateChange?.(false);
    }
  }

  private async finishRun(run: OwnedRun, finished: boolean): Promise<void> {
    if (finished && !run.unauthorized && !run.upgrade) {
      // Gửi xong mới kéo, để máy chủ là bản đúng (tab 5)
      try {
        await this.pullTrips(run);
      } catch (err) {
        // Kéo chuyến lỗi không ảnh hưởng kết quả đẩy outbox
        this.noteFailure(run, err);
      }
      await this.db.meta.put({ key: 'lastSyncedAt', value: new Date().toISOString() });
    }
    if (run.upgrade && !run.unauthorized) {
      await this.finishUpgrade(run);
    }
  }

  /** Gửi hàng chờ theo thứ tự, tách và cách ly sự kiện hỏng. */
  private async drainQueue(run: OwnedRun, sos: SosRun | null): Promise<QueueResult> {
    const { summary } = run;
    const deviceId = await getOrCreateDbDeviceId(this.db);
    // Để lượt sau, không gửi lặp ngay trong lượt này
    const skippedIds = new Set<string>();
    let answered = false;
    const stopped = () => ({ finished: false, answered });
    // Tìm sự kiện hỏng: lô nhỏ dần, sự kiện lỗi khi đi một mình chỉ bị cách ly khi máy chủ có trả lời lô khác
    let batchSize = SYNC_BATCH_SIZE;
    // Máy chủ đã trả lời kể từ lần cách ly gần nhất; chưa thì có thể nó vừa hỏng chung, phải thử lại từ đầu
    let healthy = false;
    let isolating = false;
    let probes: { ev: OutboxEvent; err: unknown }[] = [];

    // Gửi từng lô ≤ 50 theo đúng thứ tự deviceTime
    for (;;) {
      const pendingBlobs = await blobsOf(this.db, run.owner, 'PENDING');
      const blockedEventIds = new Set(pendingBlobs.map((b) => b.eventId));
      const pendingAll = (await this.pendingEvents(run.owner)).filter(
        (ev) => !skippedIds.has(ev.eventId),
      );

      // Đang chờ GPS thì cũng giữ chỗ, tối đa `LOCATION_WAIT_MS` (Đ-76); đăng xuất thì gửi luôn
      if (!run.logout) {
        for (const ev of pendingAll) {
          if (isAwaitingLocation(ev, this.clock.now())) {
            blockedEventIds.add(ev.eventId);
          }
        }
      }

      // Giữ đúng thứ tự: dừng ở sự kiện đầu tiên còn chờ ảnh hoặc toạ độ. Vị trí điện thoại được vượt hàng (Đ-41)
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
        const outcome = known ?? (await this.sendSos(run, next));
        if (outcome === null) {
          return stopped();
        }
        if (outcome === 'RULE') {
          await this.settleRefusedSos(run, next);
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
        outcome = await run.transport.sendEventsBatch(deviceId, readyBatch.map(toPayload));
        if (run.logout && !outcome.upgradeRequired && !hasResultFor(readyBatch, outcome)) {
          throw new NoResultError();
        }
      } catch (err) {
        if (err instanceof SessionChangedError) {
          throw err;
        }
        const kind = err instanceof NoResultError ? 'SERVER_ERROR' : classifySyncError(err);
        const single = readyBatch.length === 1 ? readyBatch[0] : undefined;
        if (kind !== 'REFUSED' && !(kind === 'SERVER_ERROR' && (isolating || run.logout))) {
          await this.keepAfterError(run, err, readyBatch, isolating);
          return stopped();
        }
        isolating = true;
        if (!single) {
          batchSize = healthy ? Math.ceil(readyBatch.length / 2) : 1;
        } else if (healthy) {
          await this.quarantine(single, reasonOfError(err));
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
        return stopped();
      }
      answered = true;
      healthy = true;
      for (const probe of probes) {
        await this.quarantine(probe.ev, reasonOfError(probe.err));
      }
      if (probes.length > 0) {
        batchSize = SYNC_BATCH_SIZE;
        probes = [];
      }
      await clearRetryState(this.db);
      summary.sentCount += readyBatch.length;
      const deferred = await this.applyResults(run, readyBatch, outcome, overtakingIds);
      deferred.forEach((id) => skippedIds.add(id));

      if (outcome.upgradeRequired) {
        run.upgrade = true;
        return stopped();
      }
    }

    const lastProbe = probes.at(-1);
    if (lastProbe) {
      // Không lô nào được trả lời: máy chủ hỏng chung, mọi sự kiện vẫn chờ
      await this.keepAfterError(
        run,
        lastProbe.err,
        probes.map((p) => p.ev),
        true,
      );
      return stopped();
    }
    return { finished: true, answered };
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
    run: OwnedRun,
    err: unknown,
    batch: OutboxEvent[],
    isolated: boolean,
  ): Promise<void> {
    this.noteFailure(run, err);
    await this.db.transaction('rw', this.db.outbox, async () => {
      for (const ev of batch) {
        await this.db.outbox.update(ev.eventId, { retryCount: ev.retryCount + 1 });
      }
    });
    const kind = classifySyncError(err);
    if (kind === 'UNAUTHORIZED' || kind === 'UPGRADE') {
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
    run: OwnedRun,
    batch: OutboxEvent[],
    outcome: DriverEventsBatchOutcome,
    overtakingIds: ReadonlySet<string>,
  ): Promise<string[]> {
    const { summary } = run;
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
          const log = await this.markRejected(original, item.reasonCode ?? null, summary);
          if (original.type !== LOCATION_SAMPLES) {
            rejectedLogs.push(log);
          }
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

    await this.sendLogs(run, rejectedLogs);
    return deferred;
  }

  private async markRejected(
    ev: OutboxEvent,
    reasonCode: string | null,
    summary: SyncRunSummary,
  ): Promise<DriverClientLogEntry> {
    summary.rejectedCount += 1;
    this.refusedIds.add(ev.eventId);
    await this.db.outbox.update(ev.eventId, {
      status: 'REJECTED',
      lastError: 'REJECTED_BY_SERVER',
      ...(reasonCode ? { reasonCode } : {}),
    });
    return {
      level: 'ERROR',
      code: 'DRIVER_EVENT_REJECTED',
      message: `Event ${ev.eventId} (${ev.type}) rejected by server`,
      occurredAt: new Date().toISOString(),
      appVersion: ev.appVersion,
    };
  }

  private async sendLogs(run: OwnedRun, entries: DriverClientLogEntry[]): Promise<void> {
    if (entries.length === 0) {
      return;
    }
    try {
      await run.transport.sendClientLogs(await getOrCreateDbDeviceId(this.db), entries);
    } catch {
      // Không làm hỏng vòng đồng bộ nếu gửi log thất bại
    }
  }

  private noteFailure(run: OwnedRun, err: unknown): void {
    if (err instanceof SessionChangedError || err instanceof NoResultError) {
      return;
    }
    const kind = classifySyncError(err);
    if (kind === 'TRANSIENT') {
      run.temporary = true;
    } else if (kind === 'UNAUTHORIZED' && !run.unauthorized) {
      run.unauthorized = true;
      this.callbacks.onUnauthorized?.();
    } else if (kind === 'PASSWORD_CHANGE') {
      this.callbacks.onPasswordChangeRequired?.();
    }
  }

  /** Báo văn phòng, mỗi yêu cầu tối đa 50 việc. Trả về mã đã được xác nhận; lỗi thì thiếu mã, việc ở lại máy. */
  private async report(
    run: OwnedRun,
    items: readonly { ev: OutboxEvent; reason: string }[],
  ): Promise<Set<string>> {
    const confirmed = new Set<string>();
    if (!run.transport.reportUndeliverable) {
      run.unsupported = true;
      return confirmed;
    }
    const deviceId = await getOrCreateDbDeviceId(this.db);
    for (let i = 0; i < items.length; i += SYNC_BATCH_SIZE) {
      const part = items.slice(i, i + SYNC_BATCH_SIZE);
      try {
        const accepted = await run.transport.reportUndeliverable(
          deviceId,
          part.map(({ ev, reason }) => toUndeliverable(ev, reason)),
        );
        const sent = new Set(part.map(({ ev }) => ev.eventId));
        accepted.filter((id) => sent.has(id)).forEach((id) => confirmed.add(id));
      } catch (err) {
        if (err instanceof SessionChangedError) {
          throw err;
        }
        this.noteFailure(run, err);
        run.unsupported ||= err instanceof ApiError && err.status === 404;
        if (run.temporary || run.unauthorized || run.upgrade || run.unsupported) {
          break;
        }
      }
    }
    if (confirmed.size > 0) {
      this.callbacks.onHandedOver?.(confirmed.size);
    }
    return confirmed;
  }

  /** Bàn giao các việc: vị trí thì chỉ xoá và đếm; việc khác chỉ rời máy khi văn phòng xác nhận. */
  private async handOver(
    run: OwnedRun,
    items: readonly { ev: OutboxEvent; reason: string }[],
    giveUpPhotos: boolean,
  ): Promise<boolean> {
    const samples = items.filter(({ ev }) => ev.type === LOCATION_SAMPLES);
    if (samples.length > 0) {
      await this.sendLogs(run, await dropLocationSamples(this.db, samples));
    }
    const events = items.filter(({ ev }) => ev.type !== LOCATION_SAMPLES);
    // Việc bị từ chối sau khi đã báo thì gửi lại cùng mã: máy chủ không thêm gì, nhưng phải xác nhận mới được xoá
    const known = events.filter(
      ({ ev }) => ev.reportedAt !== undefined && ev.status !== 'REJECTED',
    );
    const unknown = events.filter((item) => !known.includes(item));
    const confirmed = unknown.length > 0 ? await this.report(run, unknown) : new Set<string>();
    const done = [...known, ...unknown.filter(({ ev }) => confirmed.has(ev.eventId))];
    await settleHandedOver(
      this.db,
      done.map(({ ev }) => ev),
      giveUpPhotos,
      this.clock.now(),
    );
    return confirmed.size === unknown.length;
  }

  private async handOverFailed(run: OwnedRun, trigger: RunTrigger): Promise<void> {
    const waiting = trigger === 'auto' && isWaiting(this.handoverRetryAt, this.clock.now());
    const items = (await eventsOf(this.db, run.owner, ['REJECTED', 'QUARANTINED']))
      .filter(
        (ev) => !(ev.status === 'QUARANTINED' && isPhotoLoss(ev) && ev.reportedAt !== undefined),
      )
      .filter((ev) => !waiting || ev.type === SOS)
      .sort(byDeviceTime)
      .map((ev) => ({ ev, reason: reasonOfEvent(ev) }));
    if (items.length === 0) {
      return;
    }
    const complete = await this.handOver(run, items, false);
    if (!waiting) {
      this.handoverRetryAt = complete ? 0 : this.clock.now() + MAX_WAIT_MS;
    }
  }

  /**
   * Việc không rõ của ai (nâng cấp từ bản cũ): báo văn phòng dưới phiên đang có, rồi tải ảnh (EP-004-R01). Không ai chụp
   * lại được các ảnh này, nên sự kiện chỉ rời máy khi ảnh đã lên kho hoặc không còn đọc được.
   */
  private async handOverOwnerless(run: OwnedRun, trigger: RunTrigger): Promise<void> {
    const waiting = trigger === 'auto' && isWaiting(this.ownerlessRetryAt, this.clock.now());
    if (waiting || run.unauthorized) {
      return;
    }
    const events = (await ownerlessEvents(this.db)).sort(byDeviceTime);
    if (events.length === 0) {
      return;
    }
    const samples = events.filter((ev) => ev.type === LOCATION_SAMPLES);
    if (samples.length > 0) {
      const dropped = samples.map((ev) => ({ ev, reason: OWNER_UNKNOWN }));
      await this.sendLogs(run, await dropLocationSamples(this.db, dropped));
    }
    const rest = events.filter((ev) => ev.type !== LOCATION_SAMPLES);
    const unreported = rest.filter((ev) => ev.reportedAt === undefined);
    const confirmed = await this.report(
      run,
      unreported.map((ev) => ({ ev, reason: OWNER_UNKNOWN })),
    );
    await this.db.outbox
      .where('eventId')
      .anyOf([...confirmed])
      .modify({ reportedAt: this.clock.now() });
    // Hàm, vì các cờ có thể đổi sau mỗi yêu cầu. Mất mạng thì ảnh sau cũng vậy: đừng chờ hết thời hạn từng ảnh
    const mustStop = () => run.unauthorized || run.upgrade || run.temporary;
    let complete = true;
    for (const ev of rest) {
      const known = ev.reportedAt !== undefined || confirmed.has(ev.eventId);
      if (known && !mustStop() && (await this.photosSettled(run, ev))) {
        await settleHandedOver(this.db, [ev], true, this.clock.now());
      } else {
        complete = false;
      }
    }
    this.ownerlessRetryAt = complete ? 0 : this.clock.now() + MAX_WAIT_MS;
  }

  /** Tải ảnh còn lại của một sự kiện; `false` khi còn ảnh nguyên vẹn mà chưa lên được. */
  private async photosSettled(run: OwnedRun, ev: OutboxEvent): Promise<boolean> {
    const blobs = await this.db.blobs
      .where('eventId')
      .equals(ev.eventId)
      .filter((blob) => blob.status !== 'UPLOADED')
      .toArray();
    for (const blob of blobs) {
      if (!run.transport.uploadBlob) {
        return false;
      }
      try {
        await this.markPhotoUploaded(blob, await run.transport.uploadBlob(blob));
      } catch (err) {
        if (err instanceof SessionChangedError) {
          throw err;
        }
        if (!(err instanceof PhotoLostError)) {
          this.noteFailure(run, err);
          return false;
        }
        if (err.reason !== 'PHOTO_UNREADABLE') {
          return false;
        }
      }
    }
    return true;
  }

  /** Lượt gửi đã đi hết những gì gửi được: bàn giao phần còn lại, rồi cho biết đăng xuất được chưa (EP-004-V20). */
  private async settleLogout(
    run: OwnedRun,
    logout: NonNullable<OwnedRun['logout']>,
  ): Promise<void> {
    if (!(await this.settled(run, logout))) {
      const rest = await eventsOf(this.db, run.owner);
      const lost = await blobsOf(this.db, run.owner, 'FAILED');
      const photos = lost.length + run.photoErrors.length;
      if (photos > 0 && !logout.giveUpPhotos) {
        logout.check = { state: 'PHOTOS', count: photos };
        return;
      }
      // Việc bị từ chối hoặc cách ly đã thử bàn giao ở trên; chỉ còn việc chưa thử và việc mất ảnh đã báo
      const items = rest
        .filter((ev) => ev.status === 'PENDING' || isPhotoLoss(ev))
        .sort(byDeviceTime)
        .map((ev) => ({ ev, reason: ev.status === 'PENDING' ? NOT_ACCEPTED : reasonOfEvent(ev) }));
      await this.handOver(run, items, true);
      if (!(await this.settled(run, logout))) {
        const kept = await eventsOf(this.db, run.owner);
        logout.check = {
          state: 'READY',
          left: kept.length,
          sos: kept.some((ev) => ev.type === SOS),
        };
      }
    }
    if (logout.check.state === 'READY') {
      // Lần đăng nhập sau phải bàn giao phần còn lại ngay, không theo thời gian chờ của lượt này
      await clearRetryState(this.db);
      this.handoverRetryAt = 0;
    }
  }

  /** Đã có kết luận chưa, không cần bàn giao thêm. */
  private async settled(run: OwnedRun, logout: NonNullable<OwnedRun['logout']>): Promise<boolean> {
    if (run.unauthorized) {
      logout.check = { state: 'STOPPED' };
    } else if (run.upgrade) {
      await this.finishUpgrade(run);
      logout.check = { state: 'STOPPED' };
    } else if ((await eventsOf(this.db, run.owner)).length === 0) {
      logout.check = { state: 'READY', left: 0, sos: false };
    } else if (run.temporary) {
      logout.check = { state: 'WAITING' };
    } else if (run.unsupported) {
      logout.check = { state: 'BLOCKED' };
    } else {
      return false;
    }
    return true;
  }

  private async pullTrips({ owner, transport }: OwnedRun): Promise<void> {
    const generation = this.generation;
    const isStale = async () =>
      generation !== this.generation || (await readSessionOwner(this.db)) !== owner;
    const cursor = (await this.db.meta.get(TRIPS_CURSOR_KEY))?.value ?? null;
    const page = await transport.fetchDriverTrips(cursor);
    if (page && (await applyTripsPage(this.db, page, isStale)) && cursor !== null) {
      const full = await transport.fetchDriverTrips(null);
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
  private async uploadPhotos(run: OwnedRun, trigger: RunTrigger): Promise<unknown> {
    const { owner, transport } = run;
    let lastError: unknown = null;
    if (!transport.uploadBlob) {
      return lastError;
    }
    const pending = await blobsOf(this.db, owner, 'PENDING');
    const refused = (await blobsOf(this.db, owner, 'FAILED')).filter(
      (blob) =>
        blob.failReason !== 'PHOTO_UNREADABLE' &&
        (trigger === 'manual' ||
          trigger === 'logout' ||
          Math.abs(this.clock.now() - (blob.failedAt ?? 0)) >= LOST_PHOTO_RETRY_MS),
    );
    for (const blob of [...pending, ...refused]) {
      try {
        await this.markPhotoUploaded(blob, await transport.uploadBlob(blob));
      } catch (err) {
        if (err instanceof SessionChangedError) {
          throw err;
        }
        if (err instanceof PhotoLostError) {
          await this.markPhotoLost(blob, err.reason);
          continue;
        }
        const kind = classifySyncError(err);
        if (kind === 'UNAUTHORIZED' || kind === 'UPGRADE') {
          // Mọi ảnh khác cũng nhận cùng câu trả lời; sự kiện và ảnh giữ nguyên
          this.noteFailure(run, err);
          return err;
        }
        const unreachable = !(err instanceof ApiError || err instanceof S3UploadError);
        if (blob.status === 'FAILED') {
          await this.postponeRefused(unreachable ? refused.slice(refused.indexOf(blob)) : [blob]);
        } else {
          // Giữ nguyên trạng thái để thử lại ở lần đồng bộ sau
          lastError = err;
          if (kind === 'TRANSIENT') {
            run.temporary = true;
          } else if (run.logout?.giveUpPhotos) {
            await this.markPhotoLost(blob, 'PHOTO_REFUSED');
          } else {
            run.photoErrors.push(blob);
          }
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
