import 'fake-indexeddb/auto';
import Dexie from 'dexie';
import { afterEach, beforeEach, describe, expect, it, vi as vitest } from 'vitest';
import { ApiError } from '@tms/api-client';
import { type DriverTripsPage } from '../api/driverApi.js';
import { claimLocalTrips, forgetSession } from '../session/sessionCache.js';
import {
  DriverSyncEngine,
  type SyncCallbacks,
  type SyncTransport,
  type SyncTrigger,
} from '../sync/syncEngine.js';
import { readRetryState, readSosRetryAt } from '../sync/syncRetry.js';
import { stopFixture, tripFixture } from '../trips/fixtures.js';
import { LOCAL_SHIFT_KEY } from '../trips/localEffects.js';
import { findLostPhotos } from '../trips/photoRetake.js';
import { applyTripsPage } from '../trips/tripStore.js';
import {
  countForeignEvents,
  hasPendingOutbox,
  isPendingOverdue,
  type LocalBlob,
  recordDriverAction,
  TmsDriverDb,
} from './driverDb.js';

const T0 = Date.parse('2026-12-23T01:00:00Z');
const A = 'driver-a';
const B = 'driver-b';
const id = (i: number) => `ev-${String(i).padStart(3, '0')}`;

const photo = (eventId: string, status: LocalBlob['status'] = 'PENDING'): LocalBlob => ({
  blobId: `blob-${eventId}`,
  eventId,
  mimeType: 'image/jpeg',
  data: new Blob(['x']),
  status,
  s3Key: `key-${eventId}`,
  sha256: 'a'.repeat(64),
  createdAt: 1,
});

let name: string;
let db: TmsDriverDb;
beforeEach(() => {
  name = `tms-owner-${String(Math.random())}`;
  db = new TmsDriverDb(name);
});
afterEach(async () => {
  await db.delete();
});

describe('Nâng cấp hàng chờ lên phiên bản 2 (EP-004-T01)', () => {
  /** Đúng lược đồ và dữ liệu của ứng dụng trước khi có chủ sự kiện. */
  function openVersion1(): Dexie {
    const old = new Dexie(name);
    old.version(1).stores({
      trips: 'id, status, updatedAt',
      stops: 'id, tripId, seq',
      tasks: 'id, stopId, tripId, status',
      outbox: 'eventId, status, deviceTime, createdAt',
      blobs: 'blobId, eventId, status',
      meta: 'key',
    });
    return old;
  }
  const oldEvent = (i: number, status = 'PENDING') => ({
    eventId: id(i),
    type: 'STOP_ARRIVED',
    tripId: 'trip-1',
    stopId: null,
    stopTaskId: null,
    deviceTime: new Date(T0 + i * 1000).toISOString(),
    location: null,
    appVersion: '1.0.0',
    payload: { n: i },
    status,
    createdAt: T0 + i,
    retryCount: i % 3,
    lastError: status === 'REJECTED' ? 'REJECTED_BY_SERVER' : null,
  });
  async function fillVersion1(owner: string | null) {
    const old = openVersion1();
    const events = Array.from({ length: 200 }, (_, i) =>
      oldEvent(i, i % 50 === 0 ? 'REJECTED' : 'PENDING'),
    );
    await old.table('outbox').bulkAdd(events);
    await old.table('blobs').bulkAdd([photo(id(3)), photo(id(4), 'FAILED')]);
    await old
      .table('meta')
      .bulkAdd([
        { key: 'deviceId', value: 'device-1' },
        ...(owner ? [{ key: 'tripsOwner', value: owner }] : []),
      ]);
    old.close();
    return events;
  }

  it('TC-101-U1 200 sự kiện kèm ảnh còn nguyên và mang tên người đang có chuyến trên máy', async () => {
    const before = await fillVersion1(A);
    const after = await db.outbox.orderBy('eventId').toArray();
    expect(after).toEqual(before.map((ev) => ({ ...ev, ownerUserId: A })));
    expect(await db.blobs.count()).toBe(2);
    expect((await db.meta.get('deviceId'))?.value).toBe('device-1');
  });

  it('TC-101-U2 không biết của ai thì cách ly, không bao giờ gửi, không chặn ai', async () => {
    await fillVersion1(null);
    await claimLocalTrips(db, A);
    const send = vitest.fn<SyncTransport['sendEventsBatch']>();
    const upload = vitest.fn<NonNullable<SyncTransport['uploadBlob']>>();
    await engine(db, { sendEventsBatch: send, uploadBlob: upload }).syncNow('manual');
    expect(send).not.toHaveBeenCalled();
    expect(upload).not.toHaveBeenCalled();
    const all = await db.outbox.toArray();
    expect(all).toHaveLength(200);
    expect(all.every((e) => e.status === 'QUARANTINED' && e.lastError === 'OWNER_UNKNOWN')).toBe(
      true,
    );
    expect(await hasPendingOutbox(db)).toBe(false);
    expect(await countForeignEvents(db)).toBe(200);
  });

  it('tab chạy mã cũ ghi thêm sau khi nâng cấp: sự kiện được gán cho người đang có chuyến trên máy', async () => {
    await claimLocalTrips(db, A);
    await db.outbox.count();
    const old = openVersion1();
    await old.table('outbox').add(oldEvent(1));
    old.close();
    await claimLocalTrips(db, B);
    expect((await db.outbox.get(id(1)))?.ownerUserId).toBe(A);
  });

  it('tab chạy mã cũ ghi giữa phiên: lượt đồng bộ kế tiếp gửi luôn, không đợi mở lại ứng dụng', async () => {
    await claimLocalTrips(db, A);
    const old = openVersion1();
    await old.table('outbox').add(oldEvent(1));
    old.close();
    const send = vitest.fn(applied);
    await engine(db, { sendEventsBatch: send }).syncNow('auto');
    expect(send.mock.calls.flatMap(([, events]) => events.map((e) => e.eventId))).toEqual([id(1)]);
  });
});

const applied: SyncTransport['sendEventsBatch'] = (_, events) =>
  Promise.resolve({
    results: events.map((e) => ({ eventId: e.eventId, result: 'APPLIED', flags: [] })),
    serverTime: '2026-12-23T01:00:00Z',
    upgradeRequired: false,
  });
function engine(
  on: TmsDriverDb,
  transport: Partial<SyncTransport> = {},
  callbacks: SyncCallbacks = {},
) {
  return new DriverSyncEngine(
    on,
    {
      sendEventsBatch: applied,
      sendClientLogs: () => Promise.resolve(),
      fetchDriverTrips: () => Promise.resolve(null),
      uploadBlob: (b) => Promise.resolve(b.blobId),
      ...transport,
    },
    callbacks,
    { now: () => T0, random: () => 0 },
  );
}

describe('Hai tài xế trên một máy (EP-004-T01, T-09)', () => {
  let send: ReturnType<typeof vitest.fn<SyncTransport['sendEventsBatch']>>;
  const sent = () => send.mock.calls.flatMap(([, events]) => events.map((e) => e.eventId));
  const add = (i: number, type = 'STOP_ARRIVED', blobs: LocalBlob[] = []) =>
    recordDriverAction(db, {
      eventId: id(i),
      type,
      tripId: 'trip-1',
      stopId: 'stop-1',
      deviceTime: new Date(T0 + i * 1000).toISOString(),
      nowMs: T0 + i,
      blobs,
    });
  const switchTo = async (user: string) => {
    await forgetSession(db);
    await claimLocalTrips(db, user);
  };
  const sync = (trigger: SyncTrigger = 'manual') =>
    engine(db, { sendEventsBatch: send }).syncNow(trigger);

  beforeEach(async () => {
    send = vitest.fn(applied);
    await claimLocalTrips(db, A);
  });

  it('không có người đăng nhập thì không ghi thao tác', async () => {
    await db.meta.clear();
    await expect(add(1)).rejects.toThrow('NO_OWNER');
    expect(await db.outbox.count()).toBe(0);
  });

  it('TC-101-U3 B đăng nhập: không gửi việc của A; A đăng nhập lại thì gửi đúng thứ tự', async () => {
    await add(2);
    await add(1);
    await switchTo(B);
    await add(3);
    await sync();
    expect(sent()).toEqual([id(3)]);

    await switchTo(A);
    await sync();
    expect(sent()).toEqual([id(3), id(1), id(2)]);
    expect(await db.outbox.count()).toBe(0);
  });

  it('TC-101-U4 phiên đổi giữa lượt: không gửi thêm yêu cầu nào', async () => {
    for (let i = 0; i < 60; i += 1) {
      await add(i);
    }
    const fetchDriverTrips = vitest.fn(() => Promise.resolve(null));
    send.mockImplementationOnce(async (device, events) => {
      await switchTo(B);
      return applied(device, events);
    });
    await engine(db, { sendEventsBatch: send, fetchDriverTrips }).syncNow('manual');
    expect(send).toHaveBeenCalledOnce();
    expect(fetchDriverTrips).not.toHaveBeenCalled();
    // Máy chủ đã nhận 50 việc đầu dưới tên A, nên vẫn được dọn
    expect(await db.outbox.count()).toBe(10);
  });

  it.each(['ảnh', 'SOS'])('TC-101-U4 phiên đổi khi đang gửi %s: dừng lượt', async (what) => {
    await (what === 'SOS' ? add(1, 'SOS_RAISED') : add(1, 'TASK_COMPLETED', [photo(id(1))]));
    await add(2);
    if (what === 'SOS') {
      send.mockImplementationOnce(async () => {
        await switchTo(B);
        throw new TypeError('Failed to fetch');
      });
    }
    await engine(db, {
      sendEventsBatch: send,
      uploadBlob: async (b) => {
        await switchTo(B);
        return b.blobId;
      },
    }).syncNow('manual');
    expect(send).toHaveBeenCalledTimes(what === 'SOS' ? 1 : 0);
    expect(await db.outbox.count()).toBe(2);
    expect(await readSosRetryAt(db)).toBe(0);
  });

  it('TC-101-U4 lỗi 401 của lượt cũ không đẩy B ra ngoài và không bắt B phải chờ', async () => {
    await add(1);
    const onUnauthorized = vitest.fn();
    send.mockImplementationOnce(async () => {
      await switchTo(B);
      throw new ApiError({ status: 401, code: 'UNAUTHENTICATED' });
    });
    await engine(db, { sendEventsBatch: send }, { onUnauthorized }).syncNow('manual');
    expect(onUnauthorized).not.toHaveBeenCalled();
    expect(await readRetryState(db)).toBeNull();
  });

  it('BR19_TC-101-U4 trang chuyến của A về sau khi B đăng nhập thì không ghi vào máy', async () => {
    const page: DriverTripsPage = {
      trips: [tripFixture()],
      visibleTripIds: ['trip-1'],
      nextCursor: 'c',
    };
    await engine(db, {
      fetchDriverTrips: async () => {
        await switchTo(B);
        return page;
      },
    }).syncNow('manual');
    expect(await db.trips.count()).toBe(0);
    expect(await db.meta.get('tripsCursor')).toBeUndefined();
  });

  it('TC-101-U4 bộ đếm, ảnh và kết quả trên máy của B không tính việc của A', async () => {
    await add(1);
    await add(2, 'TASK_COMPLETED', [photo(id(2), 'FAILED')]);
    await db.outbox.update(id(2), { status: 'QUARANTINED', lastError: 'PHOTO_REFUSED' });
    expect(await hasPendingOutbox(db)).toBe(true);
    expect(await findLostPhotos(db)).toHaveLength(1);

    await switchTo(B);
    await applyTripsPage(db, {
      trips: [tripFixture({ status: 'IN_PROGRESS', stops: [stopFixture({ status: 'EN_ROUTE' })] })],
      visibleTripIds: ['trip-1'],
      nextCursor: 'c',
    });
    expect((await db.stops.get('stop-1'))?.status).toBe('EN_ROUTE');
    expect(await hasPendingOutbox(db)).toBe(false);
    expect(await isPendingOverdue(db, 30, T0 + 86_400_000)).toBe(false);
    expect(await findLostPhotos(db)).toHaveLength(0);
    expect(await countForeignEvents(db)).toBe(2);

    const uploadBlob = vitest.fn((b: LocalBlob) => Promise.resolve(b.blobId));
    await engine(db, { sendEventsBatch: send, uploadBlob }).syncNow('manual');
    expect(uploadBlob).not.toHaveBeenCalled();
    expect(send).not.toHaveBeenCalled();
  });

  it('TC-101-U4 TRIP_STARTED của A không giữ SOS bị từ chối của B ở trạng thái chờ', async () => {
    await add(1, 'TRIP_STARTED');
    await switchTo(B);
    await add(2, 'SOS_RAISED');
    send.mockImplementation((_, events) =>
      Promise.resolve({
        results: events.map((e) => ({
          eventId: e.eventId,
          result: 'REJECTED',
          flags: [],
          reasonCode: 'SHIFT_REQUIRED',
        })),
        serverTime: '2026-12-23T01:00:00Z',
        upgradeRequired: false,
      }),
    );
    await sync();
    expect((await db.outbox.get(id(2)))?.status).toBe('REJECTED');
    expect((await db.outbox.get(id(1)))?.status).toBe('PENDING');
  });

  it('TC-101-U4 thời gian chờ và ca trên máy của A không áp cho B', async () => {
    await add(1);
    await add(2, 'SOS_RAISED');
    send.mockRejectedValue(new ApiError({ status: 500, code: 'X' }));
    await sync();
    await db.meta.put({ key: LOCAL_SHIFT_KEY, value: 'x' });
    expect(await readRetryState(db)).not.toBeNull();

    await claimLocalTrips(db, A);
    expect(await readRetryState(db)).not.toBeNull();
    await switchTo(B);
    expect(await readRetryState(db)).toBeNull();
    expect(await readSosRetryAt(db)).toBe(0);
    expect(await db.meta.get(LOCAL_SHIFT_KEY)).toBeUndefined();
  });

  it('TC-101-U6 giữa lúc hết phiên và lúc biết ai đăng nhập: không bộ đồng bộ nào gửi gì', async () => {
    await add(1);
    await add(2, 'SOS_RAISED');
    await forgetSession(db);
    const secondTab = new TmsDriverDb(name);
    const fetchDriverTrips = vitest.fn(() => Promise.resolve(null));
    await sync();
    await engine(secondTab, { sendEventsBatch: send, fetchDriverTrips }).syncNow('manual');
    expect(send).not.toHaveBeenCalled();
    expect(fetchDriverTrips).not.toHaveBeenCalled();

    await claimLocalTrips(db, A);
    await engine(secondTab, { sendEventsBatch: send }).syncNow('manual');
    expect(sent()).toEqual([id(2), id(1)]);
    secondTab.close();
  });
});
