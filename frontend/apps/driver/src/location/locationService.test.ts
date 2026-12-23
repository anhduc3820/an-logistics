import 'fake-indexeddb/auto';
import { afterEach, beforeEach, describe, expect, it, vi as vitest } from 'vitest';
import { TmsDriverDb } from '../db/driverDb.js';
import { captureActionLocation, ShiftLocationWatcher } from './locationService.js';
import { claimLocalTrips } from '../session/sessionCache.js';

function fakePosition(lat: number, lon: number, accuracy = 12): GeolocationPosition {
  return {
    coords: {
      latitude: lat,
      longitude: lon,
      accuracy,
      altitude: null,
      altitudeAccuracy: null,
      heading: null,
      speed: null,
      toJSON: () => ({}),
    },
    timestamp: Date.now(),
    toJSON: () => ({}),
  };
}

describe('LocationService & ShiftLocationWatcher (BR-28, P07-T06)', () => {
  let db: TmsDriverDb;

  beforeEach(async () => {
    db = new TmsDriverDb(`tms-loc-test-${String(Date.now())}-${String(Math.random())}`);
    await claimLocalTrips(db, 'driver-1');
  });

  afterEach(async () => {
    await db.delete();
  });

  it('BR28_khongGoiGeolocationKhiNgoaiCaHoacChuaDongY', async () => {
    const getCurrentPosition = vitest.fn();
    const watchPosition = vitest.fn(() => 1);
    const clearWatch = vitest.fn();
    const geo = { getCurrentPosition, watchPosition, clearWatch } as unknown as Geolocation;

    expect(
      await captureActionLocation({ inActiveShift: false, hasActiveConsent: true }, geo),
    ).toBeNull();
    expect(
      await captureActionLocation({ inActiveShift: true, hasActiveConsent: false }, geo),
    ).toBeNull();
    expect(getCurrentPosition).not.toHaveBeenCalled();

    const watcher = new ShiftLocationWatcher({ db, geo });
    watcher.updateState({ inActiveShift: false, hasActiveConsent: true });
    watcher.updateState({ inActiveShift: true, hasActiveConsent: false });
    expect(watchPosition).not.toHaveBeenCalled();
    expect(watcher.isWatching).toBe(false);
  });

  it('khongChanThaoTacKhiGpsTimeoutHoacTuChoiQuyen', async () => {
    const getCurrentPosition = vitest.fn(
      (_ok: PositionCallback, err?: PositionErrorCallback | null) => {
        err?.({
          code: 3,
          message: 'Timeout',
          PERMISSION_DENIED: 1,
          POSITION_UNAVAILABLE: 2,
          TIMEOUT: 3,
        });
      },
    );
    const geo = {
      getCurrentPosition,
      watchPosition: vitest.fn(),
      clearWatch: vitest.fn(),
    } as unknown as Geolocation;

    const loc = await captureActionLocation({ inActiveShift: true, hasActiveConsent: true }, geo);
    expect(loc).toBeNull();
    expect(getCurrentPosition).toHaveBeenCalledTimes(1);
  });

  it('BR28_tuDongNgungWatchKhiKetCaHoacRutDongY', async () => {
    const watchPosition = vitest.fn(() => 42);
    const clearWatch = vitest.fn();
    const geo = {
      getCurrentPosition: vitest.fn(),
      watchPosition,
      clearWatch,
    } as unknown as Geolocation;

    const watcher = new ShiftLocationWatcher({ db, geo });
    watcher.updateState({ inActiveShift: true, hasActiveConsent: true });
    expect(watchPosition).toHaveBeenCalledTimes(1);
    expect(watcher.isWatching).toBe(true);

    watcher.updateState({ inActiveShift: true, hasActiveConsent: false });
    expect(clearWatch).toHaveBeenCalledWith(42);
    expect(watcher.isWatching).toBe(false);
    await watcher.stopAndFlush(false);
  });

  it('gioiHanTanSuat60GiayVaDongGoiLocationSamples', async () => {
    let onPos: PositionCallback | null = null;
    const watchPosition = vitest.fn((cb: PositionCallback) => {
      onPos = cb;
      return 7;
    });
    const clearWatch = vitest.fn();
    const geo = {
      getCurrentPosition: vitest.fn(),
      watchPosition,
      clearWatch,
    } as unknown as Geolocation;

    let clockMs = Date.parse('2026-12-06T03:00:00Z');
    const queuedSpy = vitest.fn();
    const watcher = new ShiftLocationWatcher({
      db,
      geo,
      minIntervalMs: 60_000,
      flushBatchSize: 2,
      now: () => clockMs,
      onSamplesQueued: queuedSpy,
    });

    watcher.updateState({ inActiveShift: true, hasActiveConsent: true });
    expect(onPos).not.toBeNull();
    const trigger = onPos as unknown as PositionCallback;

    // Điểm 1 lúc t=0 → chấp nhận
    trigger(fakePosition(10.77, 106.7, 10));
    // Điểm 2 lúc t=30s → bị bỏ qua do chưa đủ 60s
    clockMs += 30_000;
    trigger(fakePosition(10.78, 106.71, 10));
    // Điểm 3 lúc t=60s → chấp nhận, đủ batch 2 điểm → tự flush vào outbox
    clockMs += 30_000;
    trigger(fakePosition(10.79, 106.72, 15));

    await watcher.stopAndFlush(true);

    const outboxItems = await db.outbox.toArray();
    expect(outboxItems).toHaveLength(1);
    expect(outboxItems[0]?.type).toBe('LOCATION_SAMPLES');
    const points = outboxItems[0]?.payload['points'] as Array<{ lat: number; lon: number }>;
    expect(points).toHaveLength(2);
    expect(points[0]?.lat).toBe(10.77);
    expect(points[1]?.lat).toBe(10.79);
    expect(queuedSpy).toHaveBeenCalledTimes(1);
  });
});
