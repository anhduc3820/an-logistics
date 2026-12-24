import 'fake-indexeddb/auto';
import { afterEach, beforeEach, describe, expect, it, vi as vitest } from 'vitest';
import { ApiError } from '@tms/api-client';
import {
  type DriverEventBatchResult,
  type DriverEventItemPayload,
  type DriverEventResultItem,
  type DriverTripsPage,
} from '../api/driverApi.js';
import { recordDriverAction, TmsDriverDb } from '../db/driverDb.js';
import { stopFixture, taskFixture, tripFixture } from '../trips/fixtures.js';
import { markTripSeen } from '../trips/tripActions.js';
import { DriverSyncEngine, SYNC_INTERVAL_MS, type SyncTransport } from './syncEngine.js';
import { claimLocalTrips } from '../session/sessionCache.js';

const http = (status: number) => new ApiError({ status, code: 'X' });
const T0 = Date.parse('2026-12-22T01:00:00Z');

describe('Cách ly sự kiện bị từ chối (EP-003-T02)', () => {
  let db: TmsDriverDb;
  let now: number;
  let send: ReturnType<typeof vitest.fn<SyncTransport['sendEventsBatch']>>;
  let trips: DriverTripsPage | null;

  const results = (items: DriverEventResultItem[]) => ({
    results: items,
    serverTime: '2026-12-22T01:00:00Z',
    upgradeRequired: false,
  });
  const applied = (events: DriverEventItemPayload[]) =>
    results(events.map((e) => ({ eventId: e.eventId, result: 'APPLIED' as const, flags: [] })));
  /** Máy chủ trả lỗi cho mọi lô có một trong các sự kiện hỏng. */
  const poisoned = (status: number, ...ids: string[]) => {
    send.mockImplementation((_, events) =>
      events.some((e) => ids.includes(e.eventId))
        ? Promise.reject(http(status))
        : Promise.resolve(applied(events)),
    );
  };
  const engine = () =>
    new DriverSyncEngine(
      db,
      {
        sendEventsBatch: send,
        sendClientLogs: () => Promise.resolve(),
        fetchDriverTrips: () => Promise.resolve(trips),
      },
      {},
      { now: () => now, random: () => 0 },
    );
  const id = (i: number) => `ev-${String(i).padStart(2, '0')}`;
  const add = async (count: number, type = 'STOP_ARRIVED') => {
    for (let i = 0; i < count; i += 1) {
      await recordDriverAction(db, {
        eventId: id(i),
        type,
        deviceTime: new Date(T0 + i * 1000).toISOString(),
      });
    }
  };
  const left = async () =>
    (await db.outbox.orderBy('eventId').toArray()).map((e) => `${e.eventId}:${e.status}`);

  beforeEach(async () => {
    db = new TmsDriverDb(`tms-quarantine-${String(Math.random())}`);
    await claimLocalTrips(db, 'driver-1');
    now = T0;
    trips = null;
    send = vitest.fn<SyncTransport['sendEventsBatch']>((_, events) =>
      Promise.resolve(applied(events)),
    );
  });
  afterEach(async () => {
    await db.delete();
  });

  it.each([0, 1, 30, 49])(
    'TC-009-U1 sự kiện thứ %i trong 50 bị từ chối: 49 sự kiện kia được gửi ngay trong lượt đó',
    async (bad) => {
      await add(50);
      poisoned(422, id(bad));
      await engine().syncNow();
      expect(await left()).toEqual([`${id(bad)}:QUARANTINED`]);
      expect((await db.outbox.get(id(bad)))?.lastError).toBe('HTTP_422');
    },
  );

  it('TC-009-U1 hai sự kiện hỏng cạnh nhau ở đầu hàng, thứ tự gửi vẫn giữ', async () => {
    await add(10);
    poisoned(400, id(0), id(1));
    await engine().syncNow();
    expect(await left()).toEqual([`${id(0)}:QUARANTINED`, `${id(1)}:QUARANTINED`]);
  });

  it('TC-009-U1 máy chủ trả 500 vì một sự kiện: cách ly ở lần thứ ba', async () => {
    await add(50);
    poisoned(500, id(7));
    await engine().syncNow('manual');
    await engine().syncNow('manual');
    expect(await db.outbox.count()).toBe(50);
    await engine().syncNow('manual');
    expect(await left()).toEqual([`${id(7)}:QUARANTINED`]);
  });

  it('TC-009-U2 máy chủ trả 500 cho mọi thứ trong 24 giờ: không cách ly gì, giờ đầu tối đa 20 lần gửi', async () => {
    await add(50);
    send.mockRejectedValue(http(500));
    for (; now < T0 + 86_400_000; now += SYNC_INTERVAL_MS) {
      await engine().syncNow();
      if (now === T0 + 3_600_000 - SYNC_INTERVAL_MS) {
        expect(send.mock.calls.length).toBeLessThanOrEqual(20);
      }
    }
    expect(await db.outbox.where('status').equals('PENDING').count()).toBe(50);
    // 2.880 lượt đồng bộ: 10 giây trên máy phát triển, 31–44 giây trên CI, hơn 60 giây khi máy CI chậm
  }, 120_000);

  it('TC-009-U3 kết quả lạ thì cách ly, thiếu kết quả thì giữ chờ, không xoá gì', async () => {
    await add(3);
    send.mockImplementationOnce(() =>
      Promise.resolve(
        results([
          { eventId: id(0), result: 'SOMETHING_NEW' as DriverEventBatchResult, flags: [] },
          { eventId: id(1), result: 'APPLIED', flags: [] },
        ]),
      ),
    );
    send.mockRejectedValue(http(503));
    await engine().syncNow();
    expect(await left()).toEqual([`${id(0)}:QUARANTINED`, `${id(2)}:PENDING`]);
    expect((await db.outbox.get(id(0)))?.lastError).toBe('UNKNOWN_RESULT');
  });

  it('TC-009-U3 lô đầy mà không có kết quả nào: dừng lượt, không gửi lặp', async () => {
    await add(50);
    send.mockImplementation(() => Promise.resolve(results([])));
    await engine().syncNow();
    expect(send).toHaveBeenCalledTimes(1);
    expect(await db.outbox.where('status').equals('PENDING').count()).toBe(50);
  });

  it('TC-009-U4 máy chủ từ chối mọi thứ bằng 400: không cách ly gì', async () => {
    await add(50);
    send.mockRejectedValue(http(400));
    for (let i = 0; i < 5; i += 1) {
      await engine().syncNow('manual');
    }
    expect(await db.outbox.where('status').equals('PENDING').count()).toBe(50);
  });

  it('TC-009-U2 máy chủ hỏng hẳn giữa lúc tìm sự kiện lỗi: nhiều nhất một sự kiện bị cách ly', async () => {
    await add(50);
    let calls = 0;
    send.mockImplementation((_, events) => {
      calls += 1;
      // Lô đầu lỗi, sự kiện đơn đầu tiên được nhận, rồi máy chủ từ chối mọi thứ
      return calls === 2 ? Promise.resolve(applied(events)) : Promise.reject(http(422));
    });
    await engine().syncNow();
    const quarantined = await db.outbox.where('status').equals('QUARANTINED').count();
    expect(quarantined).toBeLessThanOrEqual(1);
    expect(await db.outbox.count()).toBe(49);
  });

  it('TC-009-U1 vị trí điện thoại vượt hàng bị lỗi 500 được tách ra và xoá khi hàng chờ kẹt ảnh (EP-004-V09)', async () => {
    await recordDriverAction(db, {
      eventId: id(0),
      type: 'TASK_COMPLETED',
      deviceTime: new Date(T0).toISOString(),
      blobs: [
        {
          blobId: 'p1',
          eventId: id(0),
          mimeType: 'image/jpeg',
          data: new Blob(['x']),
          status: 'PENDING',
          s3Key: 'p1',
          createdAt: 1,
        },
      ],
    });
    for (const i of [1, 2]) {
      await recordDriverAction(db, {
        eventId: id(i),
        type: 'LOCATION_SAMPLES',
        deviceTime: new Date(T0 + i * 1000).toISOString(),
      });
    }
    poisoned(500, id(1));
    for (let i = 0; i < 3; i += 1) {
      await engine().syncNow('manual');
    }
    expect(await left()).toEqual([`${id(0)}:PENDING`]);
    // Vị trí kia vẫn tới máy chủ, đi riêng
    expect(send.mock.lastCall?.[1].map((e) => e.eventId)).toEqual([id(2)]);
  });

  it('TC-009-U4 SOS không bao giờ bị cách ly', async () => {
    await recordDriverAction(db, {
      eventId: 'sos',
      type: 'SOS_RAISED',
      deviceTime: new Date(T0 - 1000).toISOString(),
    });
    await add(5);
    poisoned(422, 'sos');
    for (let i = 0; i < 4; i += 1) {
      await engine().syncNow('manual');
    }
    expect(await left()).toEqual(['sos:PENDING']);
  });

  it('TC-009-U4 việc của sự kiện bị cách ly vẫn hiện trên máy sau khi kéo chuyến', async () => {
    trips = {
      trips: [
        tripFixture({ status: 'IN_PROGRESS', stops: [stopFixture({ tasks: [taskFixture()] })] }),
      ],
      visibleTripIds: ['trip-1'],
      nextCursor: 'c1',
    };
    await engine().syncNow();
    await recordDriverAction(db, {
      eventId: id(0),
      type: 'STOP_ARRIVED',
      tripId: 'trip-1',
      stopId: 'stop-1',
      deviceTime: new Date(T0).toISOString(),
    });
    await recordDriverAction(db, {
      eventId: id(1),
      type: 'LOCATION_SAMPLES',
      deviceTime: new Date(T0 + 1000).toISOString(),
    });
    poisoned(422, id(0));
    await engine().syncNow();
    expect(await left()).toEqual([`${id(0)}:QUARANTINED`]);
    expect((await db.stops.get('stop-1'))?.status).toBe('ARRIVED');
  });

  it('TC-009-U4 đã xem chuyến mà sự kiện bị cách ly thì không tạo thêm sự kiện mới', async () => {
    await recordDriverAction(db, { eventId: id(0), type: 'TRIP_SEEN', tripId: 'trip-1' });
    await db.outbox.update(id(0), { status: 'QUARANTINED' });
    expect(await markTripSeen(db, 'trip-1')).toBe(false);
  });
});
