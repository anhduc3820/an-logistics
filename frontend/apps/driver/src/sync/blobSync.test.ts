import 'fake-indexeddb/auto';
import { afterEach, beforeEach, describe, expect, it, vi as vitest } from 'vitest';
import { type DriverEventsBatchOutcome } from '../api/driverApi.js';
import { type LocalBlob, recordDriverAction, TmsDriverDb } from '../db/driverDb.js';
import { DriverSyncEngine, type SyncTransport } from './syncEngine.js';
import { claimLocalTrips } from '../session/sessionCache.js';

function blob(eventId: string, key: string): LocalBlob {
  return {
    blobId: key,
    eventId,
    mimeType: 'image/jpeg',
    data: new Blob(['x']),
    status: 'PENDING',
    s3Key: key,
    sha256: 'a'.repeat(64),
    createdAt: 1,
  };
}

describe('Ảnh lên S3 trước, sự kiện gửi sau (tab 5 § đồng bộ, DRV-05)', () => {
  let db: TmsDriverDb;
  beforeEach(async () => {
    db = new TmsDriverDb(`tms-blob-${String(Math.random())}`);
    await claimLocalTrips(db, 'driver-1');
  });
  afterEach(async () => {
    await db.delete();
  });

  const ok = (ids: string[]): DriverEventsBatchOutcome => ({
    results: ids.map((eventId) => ({ eventId, result: 'APPLIED' as const, flags: [] })),
    serverTime: '2026-12-09T00:00:00Z',
    upgradeRequired: false,
  });

  function transport(upload: SyncTransport['uploadBlob']) {
    const send = vitest.fn((_: string, events: { eventId: string }[]) =>
      Promise.resolve(ok(events.map((e) => e.eventId))),
    );
    const t: SyncTransport = {
      sendEventsBatch: send,
      sendClientLogs: vitest.fn(() => Promise.resolve()),
      fetchDriverTrips: vitest.fn(() => Promise.resolve(null)),
      ...(upload ? { uploadBlob: upload } : {}),
    };
    return { t, send };
  }

  const at = (minute: number) => `2026-12-09T00:0${String(minute)}:00Z`;
  const withPhoto = (eventId: string, minute: number) => ({
    eventId,
    type: 'TASK_COMPLETED',
    tripId: 't',
    deviceTime: at(minute),
    payload: { photoKeys: ['k1'] },
    blobs: [blob(eventId, 'k1')],
  });
  const plain = (eventId: string, minute: number, type = 'STOP_DEPARTED') => ({
    eventId,
    type,
    tripId: 't',
    deviceTime: at(minute),
  });
  const failingOnce = () =>
    vitest
      .fn<NonNullable<SyncTransport['uploadBlob']>>()
      .mockRejectedValueOnce(new Error('offline'))
      .mockResolvedValue('k1');
  const sentIds = (send: ReturnType<typeof transport>['send']) =>
    send.mock.calls.flatMap(([, evs]) => evs.map((e) => e.eventId));

  it('BR15_anhChuaLen_chanSuKienPhiaSau_deGiuDungThuTu', async () => {
    await recordDriverAction(db, plain('ev-before', 1, 'STOP_ARRIVED'));
    await recordDriverAction(db, withPhoto('ev-photo', 2));
    await recordDriverAction(db, plain('ev-after', 3));
    const { t, send } = transport(failingOnce());
    const engine = new DriverSyncEngine(db, t);

    await engine.syncNow();
    expect(sentIds(send)).toEqual(['ev-before']);
    expect(await db.outbox.count()).toBe(2);

    await engine.syncNow();
    expect(sentIds(send)).toEqual(['ev-before', 'ev-photo', 'ev-after']);
    expect(await db.outbox.count()).toBe(0);
    expect(await db.blobs.get('k1')).toBeUndefined();
  });

  it('DRV08_sosVuotHangChoDangKet', async () => {
    await recordDriverAction(db, withPhoto('ev-photo', 1));
    await recordDriverAction(db, plain('ev-after', 2));
    await recordDriverAction(db, plain('ev-sos', 3, 'SOS_RAISED'));
    const { t, send } = transport(failingOnce());

    await new DriverSyncEngine(db, t).syncNow();

    expect(sentIds(send)).toEqual(['ev-sos']);
    expect(await db.outbox.get('ev-sos')).toBeUndefined();
  });

  it('BR28_viTriDienThoaiVuotHangChoDangKet', async () => {
    await recordDriverAction(db, withPhoto('ev-photo', 1));
    await recordDriverAction(db, plain('ev-after', 2));
    await recordDriverAction(db, plain('ev-loc', 3, 'LOCATION_SAMPLES'));
    const { t, send } = transport(failingOnce());

    await new DriverSyncEngine(db, t).syncNow();

    expect(sentIds(send)).toEqual(['ev-loc']);
    expect(await db.outbox.get('ev-loc')).toBeUndefined();
  });

  it('suKienVuotHangBiTuChoi_khongGuiLapTrongCungLuot', async () => {
    await recordDriverAction(db, withPhoto('ev-photo', 0));
    for (let i = 0; i < 50; i += 1) {
      await recordDriverAction(db, plain(`ev-loc-${String(i)}`, 1, 'LOCATION_SAMPLES'));
    }
    const { t, send } = transport(failingOnce());
    send.mockImplementation((_, events) =>
      Promise.resolve({
        ...ok([]),
        results: events.map((e) => ({
          eventId: e.eventId,
          result: 'REJECTED' as const,
          flags: [],
        })),
      }),
    );

    await new DriverSyncEngine(db, t).syncNow();

    expect(send).toHaveBeenCalledTimes(1);
    expect(await db.outbox.where('status').equals('PENDING').count()).toBe(51);
  });

  it('DRV08_sosVuotHangBiTuChoi_thiGiuLaiDeGuiSau', async () => {
    await recordDriverAction(db, withPhoto('ev-photo', 1));
    await recordDriverAction(db, plain('ev-sos', 2, 'SOS_RAISED'));
    const { t, send } = transport(failingOnce());
    // ca chưa mở ở máy chủ vì thao tác bắt đầu chuyến còn kẹt phía trước
    send.mockResolvedValueOnce({
      ...ok([]),
      results: [{ eventId: 'ev-sos', result: 'REJECTED', flags: [] }],
    });
    const engine = new DriverSyncEngine(db, t);

    await engine.syncNow();
    expect((await db.outbox.get('ev-sos'))?.status).toBe('PENDING');

    await engine.syncNow('manual');
    expect(await db.outbox.count()).toBe(0);
  });

  it('sự kiện không có ảnh vẫn gửi khi chưa có bộ tải ảnh nào', async () => {
    await recordDriverAction(db, { eventId: 'ev-1', type: 'STOP_ARRIVED', tripId: 't' });
    const { t, send } = transport(undefined);
    await new DriverSyncEngine(db, t).syncNow();
    expect(send).toHaveBeenCalledTimes(1);
  });
});
