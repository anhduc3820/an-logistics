import 'fake-indexeddb/auto';
import { afterEach, beforeEach, describe, expect, it, vi as vitest } from 'vitest';
import {
  type DriverEventItemPayload,
  type DriverEventLocationInput,
  type DriverEventsBatchOutcome,
} from '../api/driverApi.js';
import { LOCATION_WAIT_MS, recordDriverAction, TmsDriverDb } from '../db/driverDb.js';
import { claimLocalTrips } from '../session/sessionCache.js';
import { DriverSyncEngine, type SyncTransport } from '../sync/syncEngine.js';
import { arriveStop } from '../trips/stopActions.js';
import { recordWithLocation } from './recordWithLocation.js';

const HERE: DriverEventLocationInput = { lat: 10.9, lon: 106.7, accuracyM: 12 };

describe('Ghi thao tác ngay, gắn toạ độ sau (Đ-76, BUG-005)', () => {
  let dbName: string;
  let db: TmsDriverDb;
  let sent: DriverEventItemPayload[];
  let transport: SyncTransport;

  beforeEach(async () => {
    dbName = `tms-record-location-${String(Math.random())}`;
    db = new TmsDriverDb(dbName);
    await claimLocalTrips(db, 'driver-1');
    sent = [];
    transport = {
      sendEventsBatch: (_deviceId, events): Promise<DriverEventsBatchOutcome> => {
        sent.push(...events);
        return Promise.resolve({
          results: events.map((e) => ({ eventId: e.eventId, result: 'APPLIED', flags: [] })),
          serverTime: '2026-12-26T03:00:00Z',
          upgradeRequired: false,
        });
      },
      sendClientLogs: () => Promise.resolve(),
      fetchDriverTrips: () => Promise.resolve(null),
    };
  });

  afterEach(async () => {
    await db.delete();
  });

  const engineAt = (now: () => number) =>
    new DriverSyncEngine(db, transport, {}, { now, random: () => 0 });

  /** Bấm "Đã tới điểm" với GPS chỉ trả lời khi gọi `answer`. */
  async function arrive() {
    let answer: (location: DriverEventLocationInput | null) => void = () => undefined;
    const onReady = vitest.fn();
    const { located } = await recordWithLocation({
      db,
      captureLocation: () =>
        new Promise((resolve) => {
          answer = resolve;
        }),
      record: (location) => arriveStop(db, 'trip-1', 'stop-1', location),
      onReady,
    });
    return {
      onReady,
      locate: async (location: DriverEventLocationInput | null) => {
        answer(location);
        await located;
      },
    };
  }

  it('đóng ứng dụng khi còn chờ GPS: thao tác vẫn còn, hết giờ chờ thì gửi không kèm toạ độ', async () => {
    await arrive();
    db.close();
    db = new TmsDriverDb(dbName);

    const [kept] = await db.outbox.toArray();
    expect(kept).toMatchObject({ type: 'STOP_ARRIVED', stopId: 'stop-1', location: null });

    await engineAt(() => Date.now() + LOCATION_WAIT_MS + 1).syncNow();
    expect(sent).toMatchObject([{ type: 'STOP_ARRIVED', location: null }]);
    expect(sent[0]).not.toHaveProperty('locationWaitUntil');
    expect(await db.outbox.count()).toBe(0);
  });

  it('chưa có toạ độ thì chưa gửi và giữ thứ tự; có rồi thì gửi kèm toạ độ', async () => {
    const press = await arrive();
    await recordDriverAction(db, {
      type: 'STOP_WORK_STARTED',
      deviceTime: new Date(Date.now() + 1).toISOString(),
    });
    const engine = engineAt(Date.now);

    await engine.syncNow();
    expect(sent).toEqual([]);
    expect(press.onReady).not.toHaveBeenCalled();

    await press.locate(HERE);
    expect(press.onReady).toHaveBeenCalledOnce();
    await engine.syncNow();
    expect(sent.map((e) => [e.type, e.location])).toEqual([
      ['STOP_ARRIVED', HERE],
      ['STOP_WORK_STARTED', null],
    ]);
  });

  it('không lấy được GPS thì gửi ngay, không đợi hết giờ', async () => {
    const press = await arrive();
    await press.locate(null);

    await engineAt(Date.now).syncNow();
    expect(sent).toMatchObject([{ type: 'STOP_ARRIVED', location: null }]);
  });

  it('đăng xuất khi còn chờ GPS: gửi luôn, không bàn giao cho văn phòng', async () => {
    await arrive();

    expect(await engineAt(Date.now).syncForLogout(false)).toMatchObject({
      state: 'READY',
      left: 0,
    });
    expect(sent).toHaveLength(1);
  });

  it('đồng hồ máy bị chỉnh lùi thì không giữ sự kiện lại', async () => {
    await arrive();

    await engineAt(() => Date.now() - 3_600_000).syncNow();
    expect(sent).toHaveLength(1);
  });
});
