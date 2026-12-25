import 'fake-indexeddb/auto';
import { afterEach, beforeEach, describe, expect, it, vi as vitest } from 'vitest';
import { ApiError } from '@tms/api-client';
import { ApiHttpError, type DriverEventBatchResult } from '../api/driverApi.js';
import { type LocalBlob, recordDriverAction, TmsDriverDb } from '../db/driverDb.js';
import { DriverSyncEngine, SYNC_INTERVAL_MS, type SyncTransport } from './syncEngine.js';
import { classifySyncError, nextWaitMs } from './syncRetry.js';
import { claimLocalTrips } from '../session/sessionCache.js';

const http = (status: number) => new ApiError({ status, code: 'X' });
const T0 = Date.parse('2026-12-22T01:00:00Z');

describe('TC-008-U1 phân loại lỗi đồng bộ (EP-003-T01)', () => {
  it.each([
    [408, 'TRANSIENT'],
    [429, 'TRANSIENT'],
    [502, 'TRANSIENT'],
    [503, 'TRANSIENT'],
    [504, 'TRANSIENT'],
    [401, 'UNAUTHORIZED'],
    [400, 'REFUSED'],
    [413, 'REFUSED'],
    [422, 'REFUSED'],
    [500, 'SERVER_ERROR'],
    [403, 'SERVER_ERROR'],
    [404, 'SERVER_ERROR'],
  ])('HTTP %i là %s', (status, kind) => {
    expect(classifySyncError(http(status))).toBe(kind);
  });

  it('TC-501-U3 mã PASSWORD_CHANGE_REQUIRED có loại riêng', () => {
    const err = new ApiError({ status: 403, code: 'PASSWORD_CHANGE_REQUIRED' });
    expect(classifySyncError(err)).toBe('PASSWORD_CHANGE');
  });

  it('lỗi mạng và quá thời hạn là tạm thời', () => {
    expect(classifySyncError(new TypeError('Failed to fetch'))).toBe('TRANSIENT');
    expect(classifySyncError(new DOMException('hết hạn', 'TimeoutError'))).toBe('TRANSIENT');
  });

  it('thời gian chờ tăng dần, tối đa 5 phút, lệch không quá 10 %, theo Retry-After', () => {
    const waits = [1, 2, 3, 4, 5, 9].map((n) => nextWaitMs(n, null, () => 0));
    expect(waits).toEqual([20_000, 40_000, 80_000, 160_000, 300_000, 300_000]);
    expect(nextWaitMs(1, null, () => 1)).toBe(18_000);
    expect(nextWaitMs(1, 90_000, () => 0)).toBe(90_000);
    expect(nextWaitMs(1, 3_600_000, () => 0)).toBe(300_000);
  });
});

describe('Giãn lần gửi lại và ưu tiên SOS (EP-003-T01)', () => {
  let db: TmsDriverDb;
  let now: number;
  let send: ReturnType<typeof vitest.fn<SyncTransport['sendEventsBatch']>>;
  let upload: ReturnType<typeof vitest.fn<NonNullable<SyncTransport['uploadBlob']>>>;

  const answer = (
    events: { eventId: string }[],
    result: DriverEventBatchResult = 'APPLIED',
    reasonCode: string | null = null,
  ) => ({
    results: events.map((e) => ({ eventId: e.eventId, result, flags: [], reasonCode })),
    serverTime: '2026-12-22T01:00:00Z',
    upgradeRequired: false,
  });
  const sent = () => send.mock.calls.map(([, events]) => events.map((e) => e.eventId));
  const engine = () =>
    new DriverSyncEngine(
      db,
      {
        sendEventsBatch: send,
        sendClientLogs: () => Promise.resolve(),
        fetchDriverTrips: () => Promise.resolve(null),
        uploadBlob: upload,
      },
      {},
      { now: () => now, random: () => 0 },
    );
  const add = (eventId: string, second: number, type = 'STOP_ARRIVED', blobs: LocalBlob[] = []) =>
    recordDriverAction(db, {
      eventId,
      type,
      deviceTime: new Date(T0 + second * 1000).toISOString(),
      blobs,
    });
  const photo = (eventId: string, id: string): LocalBlob => ({
    blobId: id,
    eventId,
    mimeType: 'image/jpeg',
    data: new Blob(['x']),
    status: 'PENDING',
    s3Key: id,
    createdAt: 1,
  });

  beforeEach(async () => {
    db = new TmsDriverDb(`tms-retry-${String(Math.random())}`);
    await claimLocalTrips(db, 'driver-1');
    now = T0;
    send = vitest.fn<SyncTransport['sendEventsBatch']>((_, events) =>
      Promise.resolve(answer(events)),
    );
    upload = vitest.fn<NonNullable<SyncTransport['uploadBlob']>>((b) => Promise.resolve(b.blobId));
  });
  afterEach(async () => {
    await db.delete();
  });

  it.each([
    ['mất mạng', new TypeError('Failed to fetch')],
    ['máy chủ trả 500', http(500)],
  ])(
    'TC-008-U2 %s một giờ: tối đa 20 lần gửi, sau đó gửi đủ và đúng thứ tự',
    async (_, error) => {
      send.mockRejectedValue(error);
      for (let i = 0; i < 60; i += 1) {
        await add(`ev-${String(i).padStart(2, '0')}`, i);
      }
      for (; now < T0 + 3_600_000; now += SYNC_INTERVAL_MS) {
        // Bộ đồng bộ mới mỗi lần, như ứng dụng bị tắt và mở lại
        await engine().syncNow();
      }
      expect(send.mock.calls.length).toBeGreaterThan(5);
      expect(send.mock.calls.length).toBeLessThanOrEqual(20);

      send.mockClear();
      send.mockImplementation((_id, events) => Promise.resolve(answer(events)));
      now += 300_000;
      await engine().syncNow();
      expect(sent().flat()).toEqual([...sent().flat()].sort());
      expect(sent().flat()).toHaveLength(60);
      expect(await db.outbox.count()).toBe(0);
    },
    30_000,
  );

  it('TC-008-U2 nút bấm và có mạng lại bỏ qua thời gian chờ, thao tác mới thì không', async () => {
    await add('ev-1', 1);
    send.mockRejectedValueOnce(http(503));
    await engine().syncNow();
    await engine().syncNow('auto');
    expect(send).toHaveBeenCalledTimes(1);

    send.mockRejectedValueOnce(http(503));
    await engine().syncNow('online');
    expect(send).toHaveBeenCalledTimes(2);

    await engine().syncNow('manual');
    expect(send).toHaveBeenCalledTimes(3);
    expect(await db.outbox.count()).toBe(0);

    await add('ev-2', 2);
    await engine().syncNow();
    expect(await db.outbox.count()).toBe(0);
  });

  it('TC-008-U2 theo Retry-After; đồng hồ máy bị chỉnh lùi thì không chờ mãi', async () => {
    await add('ev-1', 1);
    send.mockRejectedValueOnce(new ApiHttpError({ status: 503, code: 'X' }, 90_000));
    await engine().syncNow();
    now += 60_000;
    await engine().syncNow();
    expect(send).toHaveBeenCalledTimes(1);

    now = T0 - 86_400_000;
    await engine().syncNow();
    expect(send).toHaveBeenCalledTimes(2);
  });

  it('TC-008-U3 SOS đi trước ảnh, một mình, dù đang trong thời gian chờ', async () => {
    const order: string[] = [];
    send.mockImplementation((_, events) => {
      order.push(events.map((e) => e.eventId).join('+'));
      return Promise.resolve(answer(events));
    });
    upload.mockImplementation((b) => {
      order.push(b.blobId);
      return Promise.resolve(b.blobId);
    });
    send.mockRejectedValueOnce(http(503));
    await add('ev-0', 0);
    await engine().syncNow();

    await add(
      'ev-1',
      1,
      'TASK_COMPLETED',
      ['p1', 'p2', 'p3', 'p4', 'p5'].map((p) => photo('ev-1', p)),
    );
    await add('ev-sos', 2, 'SOS_RAISED');
    await engine().syncNow();

    expect(order).toEqual(['ev-sos', 'p1', 'p2', 'p3', 'p4', 'p5', 'ev-0+ev-1']);
  });

  it('TC-008-U3 SOS gửi được cả khi lượt khác đang tải ảnh', async () => {
    let finish = () => {};
    upload.mockImplementation(
      (b) =>
        new Promise((resolve) => {
          finish = () => {
            resolve(b.blobId);
          };
        }),
    );
    await add('ev-1', 1, 'TASK_COMPLETED', [photo('ev-1', 'p1')]);
    const e = engine();
    const running = e.syncNow();
    await vitest.waitFor(() => {
      expect(upload).toHaveBeenCalled();
    });
    await add('ev-sos', 2, 'SOS_RAISED');
    await e.syncNow();
    expect(sent()).toEqual([['ev-sos']]);
    finish();
    await running;
  });

  it.each([
    ['500', () => Promise.reject(http(500))],
    ['quá thời hạn', () => Promise.reject(new DOMException('hết hạn', 'TimeoutError'))],
    [
      'INTERNAL_ERROR',
      (events: { eventId: string }[]) =>
        Promise.resolve(answer(events, 'REJECTED', 'INTERNAL_ERROR')),
    ],
  ])('TC-008-U3 SOS gặp %s vẫn chờ gửi, thử lại sau bước đầu tiên', async (_, fail) => {
    send.mockImplementation((_id, events) => fail(events));
    await add('ev-sos', 1, 'SOS_RAISED');
    for (let i = 0; i < 30; i += 1) {
      await engine().syncNow();
      now += SYNC_INTERVAL_MS;
    }
    expect(send.mock.calls.length).toBeGreaterThanOrEqual(30);
    expect((await db.outbox.get('ev-sos'))?.status).toBe('PENDING');
  });

  it('TC-008-U4 SOS lỗi không giữ các sự kiện khác', async () => {
    send.mockImplementation((_, events) =>
      events.some((e) => e.type === 'SOS_RAISED')
        ? Promise.reject(http(500))
        : Promise.resolve(answer(events)),
    );
    await add('ev-1', 1);
    await add('ev-sos', 2, 'SOS_RAISED');
    await add('ev-3', 3);
    await engine().syncNow();
    expect((await db.outbox.toArray()).map((e) => e.eventId)).toEqual(['ev-sos']);
    expect((await db.outbox.get('ev-sos'))?.status).toBe('PENDING');
  });

  it('TC-008-U4 SOS bị từ chối vì chưa mở ca thì gửi lại giữa bắt đầu chuyến và kết ca', async () => {
    let open = false;
    send.mockImplementation((_, events) => {
      const types = events.map((e) => e.type);
      if (types.includes('SOS_RAISED')) {
        return Promise.resolve(
          open ? answer(events) : answer(events, 'REJECTED', 'SHIFT_REQUIRED'),
        );
      }
      if (types.includes('TRIP_STARTED')) open = true;
      if (types.includes('SHIFT_ENDED')) open = false;
      return Promise.resolve(answer(events));
    });
    await add('ev-start', 1, 'TRIP_STARTED');
    await add('ev-sos', 2, 'SOS_RAISED');
    await add('ev-end', 3, 'SHIFT_ENDED');
    await engine().syncNow();
    expect(sent()).toEqual([['ev-sos'], ['ev-start'], ['ev-sos'], ['ev-end']]);
    expect(await db.outbox.count()).toBe(0);
  });

  it('TC-008-U4 SOS bị quy tắc từ chối đúng chỗ thì dừng và vẫn còn trên máy', async () => {
    send.mockImplementation((_, events) =>
      Promise.resolve(answer(events, 'REJECTED', 'SHIFT_REQUIRED')),
    );
    await add('ev-sos', 1, 'SOS_RAISED');
    await engine().syncNow();
    expect(send).toHaveBeenCalledTimes(1);
    expect((await db.outbox.get('ev-sos'))?.status).toBe('REJECTED');
  });
});
