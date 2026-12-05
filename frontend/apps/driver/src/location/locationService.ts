import { type DriverEventLocationInput } from '../api/driverApi.js';
import { recordDriverAction, type TmsDriverDb } from '../db/driverDb.js';

export interface LocationPermissionGate {
  inActiveShift: boolean;
  hasActiveConsent: boolean;
}

export interface LocationSamplePoint {
  recordedAt: string;
  lat: number;
  lon: number;
  accuracyM: number | null;
}

const ACTION_GEO_OPTIONS: PositionOptions = {
  enableHighAccuracy: true,
  timeout: 10_000,
  maximumAge: 30_000,
};

const WATCH_GEO_OPTIONS: PositionOptions = {
  enableHighAccuracy: true,
  timeout: 15_000,
  maximumAge: 30_000,
};

function getGeolocation(): Geolocation | null {
  if (typeof navigator === 'undefined' || !('geolocation' in navigator)) {
    return null;
  }
  return navigator.geolocation;
}

function toLocationInput(pos: GeolocationPosition): DriverEventLocationInput {
  return {
    lat: pos.coords.latitude,
    lon: pos.coords.longitude,
    accuracyM: Number.isFinite(pos.coords.accuracy) ? Math.round(pos.coords.accuracy) : null,
  };
}

/**
 * Lấy toạ độ tại thời điểm thao tác (enableHighAccuracy, timeout 10s, maximumAge 30s).
 * BR-28: chỉ gọi GPS khi tài xế đang trong ca VÀ có đồng ý. Không bao giờ chặn thao tác khi timeout hoặc bị từ chối.
 */
export function captureActionLocation(
  gate: LocationPermissionGate,
  geo: Geolocation | null = getGeolocation(),
): Promise<DriverEventLocationInput | null> {
  if (!gate.inActiveShift || !gate.hasActiveConsent || !geo) {
    return Promise.resolve(null);
  }
  return new Promise((resolve) => {
    try {
      geo.getCurrentPosition(
        (pos) => {
          resolve(toLocationInput(pos));
        },
        () => {
          resolve(null);
        },
        ACTION_GEO_OPTIONS,
      );
    } catch {
      resolve(null);
    }
  });
}

export interface ShiftLocationWatcherOptions {
  db: TmsDriverDb;
  onSamplesQueued?: () => void;
  minIntervalMs?: number;
  flushBatchSize?: number;
  now?: () => number;
  geo?: Geolocation | null;
}

/**
 * Theo dõi vị trí định kỳ trong ca làm việc (BR-28):
 * - Chỉ bật watchPosition khi đang trong ca VÀ có đồng ý xử lý vị trí.
 * - Tắt ngay khi kết ca hoặc rút đồng ý (clearWatch).
 * - Giới hạn tần suất tối đa 1 điểm mỗi 60 giây, gom lô vào sự kiện LOCATION_SAMPLES trong outbox.
 */
export class ShiftLocationWatcher {
  private readonly db: TmsDriverDb;
  private readonly onSamplesQueued: (() => void) | undefined;
  private readonly minIntervalMs: number;
  private readonly flushBatchSize: number;
  private readonly now: () => number;
  private readonly geo: Geolocation | null;

  private watchId: number | null = null;
  private lastAcceptedAtMs: number | null = null;
  private buffer: LocationSamplePoint[] = [];
  private pendingFlush: Promise<void> = Promise.resolve();

  constructor(options: ShiftLocationWatcherOptions) {
    this.db = options.db;
    this.onSamplesQueued = options.onSamplesQueued;
    this.minIntervalMs = options.minIntervalMs ?? 60_000;
    this.flushBatchSize = options.flushBatchSize ?? 5;
    this.now = options.now ?? (() => Date.now());
    this.geo = options.geo !== undefined ? options.geo : getGeolocation();
  }

  get isWatching(): boolean {
    return this.watchId !== null;
  }

  updateState(gate: LocationPermissionGate): void {
    const shouldWatch = gate.inActiveShift && gate.hasActiveConsent;
    if (shouldWatch && this.watchId === null) {
      this.startWatch();
    } else if (!shouldWatch && this.watchId !== null) {
      void this.stopAndFlush(gate.hasActiveConsent);
    }
  }

  async stopAndFlush(flushBuffer = true): Promise<void> {
    if (this.watchId !== null && this.geo) {
      this.geo.clearWatch(this.watchId);
      this.watchId = null;
    }
    await this.pendingFlush;
    if (flushBuffer && this.buffer.length > 0) {
      await this.flush();
    } else {
      this.buffer = [];
    }
  }

  flush(): Promise<void> {
    if (this.buffer.length === 0) {
      return this.pendingFlush;
    }
    const points = this.buffer.splice(0, this.buffer.length);
    const run = this.pendingFlush.then(async () => {
      await recordDriverAction(this.db, {
        type: 'LOCATION_SAMPLES',
        payload: { points },
        nowMs: this.now(),
      });
      this.onSamplesQueued?.();
    });
    this.pendingFlush = run.catch(() => undefined);
    return run;
  }

  private startWatch(): void {
    if (!this.geo) {
      return;
    }
    this.watchId = this.geo.watchPosition(
      (pos) => {
        this.handlePosition(pos);
      },
      () => {
        // Bỏ qua lỗi GPS tạm thời; không làm gián đoạn ứng dụng
      },
      WATCH_GEO_OPTIONS,
    );
  }

  private handlePosition(pos: GeolocationPosition): void {
    const currentMs = this.now();
    if (this.lastAcceptedAtMs !== null && currentMs - this.lastAcceptedAtMs < this.minIntervalMs) {
      return;
    }
    this.lastAcceptedAtMs = currentMs;
    this.buffer.push({
      recordedAt: new Date(currentMs).toISOString(),
      lat: pos.coords.latitude,
      lon: pos.coords.longitude,
      accuracyM: Number.isFinite(pos.coords.accuracy) ? Math.round(pos.coords.accuracy) : null,
    });
    if (this.buffer.length >= this.flushBatchSize) {
      void this.flush();
    }
  }
}
