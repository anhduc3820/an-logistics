import 'fake-indexeddb/auto';
import { afterEach, beforeEach, describe, expect, it, vi as vitest } from 'vitest';
import { ApiError } from '@tms/api-client';
import { type DriverEventBatchResult, type DriverTripsPage } from '../api/driverApi.js';
import { recordDriverAction, TmsDriverDb } from '../db/driverDb.js';
import { claimLocalTrips } from '../session/sessionCache.js';
import { stopFixture, taskFixture, tripFixture } from '../trips/fixtures.js';
import { clearLocalTrips } from '../trips/tripStore.js';
import { DriverSyncEngine, type SyncTransport } from './syncEngine.js';

function page(
  trips: DriverTripsPage['trips'],
  visibleTripIds: string[],
  nextCursor: string,
): DriverTripsPage {
  return { trips, visibleTripIds, nextCursor };
}

describe('Đồng bộ chuyến của tài xế (P09-T05a, DRV-02)', () => {
  let db: TmsDriverDb;
  let pages: DriverTripsPage[];
  let sinceSeen: Array<string | null | undefined>;
  let eventResult: DriverEventBatchResult;
  let engine: DriverSyncEngine;

  beforeEach(async () => {
    db = new TmsDriverDb(`tms-driver-trips-${String(Math.random())}`);
    await claimLocalTrips(db, 'driver-1');
    pages = [];
    sinceSeen = [];
    eventResult = 'APPLIED';
    const transport: SyncTransport = {
      sendEventsBatch: vitest.fn((_deviceId: string, events: Array<{ eventId: string }>) =>
        Promise.resolve({
          results: events.map((e) => ({ eventId: e.eventId, result: eventResult, flags: [] })),
          serverTime: '2026-12-09T00:00:00Z',
          upgradeRequired: false,
        }),
      ),
      sendClientLogs: vitest.fn(() => Promise.resolve()),
      fetchDriverTrips: vitest.fn((since?: string | null) => {
        sinceSeen.push(since);
        return Promise.resolve(pages.shift() ?? null);
      }),
    };
    engine = new DriverSyncEngine(db, transport);
  });

  afterEach(async () => {
    await db.delete();
  });

  it('lưu chuyến, điểm dừng, việc và con trỏ', async () => {
    pages = [page([tripFixture()], ['trip-1'], 'c1')];

    await engine.syncNow();

    expect((await db.trips.get('trip-1'))?.data.code).toBe('CH-2612-0001');
    expect(await db.stops.where('tripId').equals('trip-1').count()).toBe(1);
    expect((await db.tasks.get('task-1'))?.data.contactPhone).toBe('+84900000001');
    expect((await db.meta.get('tripsCursor'))?.value).toBe('c1');
  });

  it('BR19_xoá chuyến và người liên hệ khi chuyến không còn được xem', async () => {
    pages = [page([tripFixture()], ['trip-1'], 'c1'), page([], [], 'c2')];

    await engine.syncNow();
    await engine.syncNow();

    expect(await db.trips.count()).toBe(0);
    expect(await db.stops.count()).toBe(0);
    expect(await db.tasks.count()).toBe(0);
  });

  it('nhận lại cùng một chuyến không nhân đôi, điểm đã bỏ thì biến mất', async () => {
    const twoStops = tripFixture({
      stops: [
        stopFixture(),
        stopFixture({ id: 'stop-2', seq: 2, tasks: [taskFixture({ id: 'task-2' })] }),
      ],
    });
    pages = [page([twoStops], ['trip-1'], 'c1'), page([tripFixture()], ['trip-1'], 'c2')];

    await engine.syncNow();
    await engine.syncNow();

    expect(await db.trips.count()).toBe(1);
    expect(await db.stops.count()).toBe(1);
    expect(await db.tasks.count()).toBe(1);
    expect(sinceSeen).toEqual([null, 'c1']);
  });

  it('thấy chuyến chưa có trên máy trong visibleTripIds thì kéo lại toàn bộ', async () => {
    await db.meta.put({ key: 'tripsCursor', value: 'cu' });
    pages = [page([], ['trip-1'], 'c1'), page([tripFixture()], ['trip-1'], 'c2')];

    await engine.syncNow();

    expect(sinceSeen).toEqual(['cu', null]);
    expect(await db.trips.count()).toBe(1);
    expect((await db.meta.get('tripsCursor'))?.value).toBe('c2');
  });

  it('sự kiện bị CONFLICT thì kéo lại toàn bộ để lấy trạng thái của máy chủ', async () => {
    await db.meta.put({ key: 'tripsCursor', value: 'cu' });
    eventResult = 'CONFLICT';
    await recordDriverAction(db, { type: 'TRIP_ACCEPTED', tripId: 'trip-1' });
    pages = [page([tripFixture()], ['trip-1'], 'c1')];

    await engine.syncNow();

    expect(sinceSeen).toEqual([null]);
  });

  it('đăng xuất xoá chuyến, người liên hệ và con trỏ khỏi máy', async () => {
    pages = [page([tripFixture()], ['trip-1'], 'c1')];
    await engine.syncNow();

    await clearLocalTrips(db);

    expect(await db.trips.count()).toBe(0);
    expect(await db.tasks.count()).toBe(0);
    expect(await db.meta.get('tripsCursor')).toBeUndefined();
  });

  it('BR19_người khác đăng nhập trên cùng máy thì xoá chuyến, cùng người thì giữ', async () => {
    await claimLocalTrips(db, 'driver-1');
    pages = [page([tripFixture()], ['trip-1'], 'c1')];
    await engine.syncNow();

    await claimLocalTrips(db, 'driver-1');
    expect(await db.trips.count()).toBe(1);

    await claimLocalTrips(db, 'driver-2');
    expect(await db.trips.count()).toBe(0);
    expect(await db.tasks.count()).toBe(0);
  });

  it('BR19_trang chuyến về sau khi đã đăng xuất thì không được ghi lại vào máy', async () => {
    const racing = new DriverSyncEngine(db, {
      sendEventsBatch: vitest.fn(),
      sendClientLogs: vitest.fn(),
      fetchDriverTrips: async () => {
        racing.stop();
        await clearLocalTrips(db);
        return page([tripFixture()], ['trip-1'], 'c1');
      },
    });

    await racing.syncNow();

    expect(await db.trips.count()).toBe(0);
    expect(await db.tasks.count()).toBe(0);
    expect(await db.meta.get('tripsCursor')).toBeUndefined();
  });

  it('máy chủ trả 401 khi đang đồng bộ thì báo hết phiên', async () => {
    const onUnauthorized = vitest.fn();
    const expired = new DriverSyncEngine(
      db,
      {
        sendEventsBatch: vitest.fn(),
        sendClientLogs: vitest.fn(),
        fetchDriverTrips: () =>
          Promise.reject(new ApiError({ status: 401, code: 'UNAUTHENTICATED', title: '' })),
      },
      { onUnauthorized },
    );

    await expired.syncNow();

    expect(onUnauthorized).toHaveBeenCalled();
  });
});
