import 'fake-indexeddb/auto';
import { afterEach, beforeEach, describe, expect, it, vi as vitest } from 'vitest';
import { type DriverEventsBatchOutcome } from '../api/driverApi.js';
import { type LocalBlob, recordDriverAction, TmsDriverDb } from '../db/driverDb.js';
import { DriverSyncEngine, type SyncTransport } from './syncEngine.js';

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
  beforeEach(() => {
    db = new TmsDriverDb(`tms-blob-${String(Math.random())}`);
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

  it('ảnh lỗi mạng thì sự kiện chờ, ảnh lên xong thì sự kiện đi ở lượt kế', async () => {
    await recordDriverAction(db, {
      eventId: 'ev-photo',
      type: 'TASK_COMPLETED',
      tripId: 't',
      payload: { photoKeys: ['k1'] },
      blobs: [blob('ev-photo', 'k1')],
    });
    await recordDriverAction(db, { eventId: 'ev-plain', type: 'STOP_ARRIVED', tripId: 't' });

    const upload = vitest
      .fn<NonNullable<SyncTransport['uploadBlob']>>()
      .mockRejectedValueOnce(new Error('offline'))
      .mockResolvedValue('k1');
    const { t, send } = transport(upload);
    const engine = new DriverSyncEngine(db, t);

    await engine.syncNow();
    const firstBatch = send.mock.calls.flatMap(([, evs]) => evs.map((e) => e.eventId));
    expect(firstBatch).toEqual(['ev-plain']);
    expect((await db.blobs.get('k1'))?.status).toBe('PENDING');
    expect(await db.outbox.get('ev-photo')).toBeDefined();

    await engine.syncNow();
    const all = send.mock.calls.flatMap(([, evs]) => evs.map((e) => e.eventId));
    expect(all).toContain('ev-photo');
    expect(await db.outbox.get('ev-photo')).toBeUndefined();
    expect(await db.blobs.get('k1')).toBeUndefined();
  });

  it('sự kiện không có ảnh vẫn gửi khi chưa có bộ tải ảnh nào', async () => {
    await recordDriverAction(db, { eventId: 'ev-1', type: 'STOP_ARRIVED', tripId: 't' });
    const { t, send } = transport(undefined);
    await new DriverSyncEngine(db, t).syncNow();
    expect(send).toHaveBeenCalledTimes(1);
  });
});
