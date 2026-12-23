import 'fake-indexeddb/auto';
import { afterEach, beforeEach, describe, expect, it, vi as vitest } from 'vitest';
import { S3UploadError } from '../api/driverApi.js';
import { type LocalBlob, recordDriverAction, TmsDriverDb } from '../db/driverDb.js';
import { retakePhoto } from '../trips/photoRetake.js';
import { PhotoLostError, uploadBlobToS3 } from './photoUpload.js';
import { DriverSyncEngine, type SyncTransport, type SyncTrigger } from './syncEngine.js';
import { claimLocalTrips } from '../session/sessionCache.js';

const T0 = Date.parse('2026-12-22T01:00:00Z');
const photo = (eventId: string, key: string): LocalBlob => ({
  blobId: key,
  eventId,
  mimeType: 'image/jpeg',
  data: new Blob(['x']),
  status: 'PENDING',
  s3Key: key,
  sha256: 'a'.repeat(64),
  createdAt: 1,
});

describe('Ảnh không bao giờ tải lên được (EP-003-T04)', () => {
  let db: TmsDriverDb;
  let now: number;
  let lost: Map<string, Error>;
  let send: ReturnType<typeof vitest.fn<SyncTransport['sendEventsBatch']>>;
  const sent = () => send.mock.calls.flatMap(([, events]) => events);
  let uploads: string[];
  const sync = (trigger: SyncTrigger = 'manual') =>
    new DriverSyncEngine(
      db,
      {
        sendEventsBatch: send,
        sendClientLogs: () => Promise.resolve(),
        fetchDriverTrips: () => Promise.resolve(null),
        uploadBlob: (b) => {
          uploads.push(b.blobId);
          const error = lost.get(b.blobId);
          return error ? Promise.reject(error) : Promise.resolve(b.blobId);
        },
      },
      {},
      { now: () => now, random: () => 0 },
    ).syncNow(trigger);
  const add = (
    eventId: string,
    minute: number,
    type: string,
    payload: Record<string, unknown> = {},
    blobs: LocalBlob[] = [],
  ) =>
    recordDriverAction(db, {
      eventId,
      type,
      tripId: 't',
      deviceTime: new Date(T0 + minute * 60_000).toISOString(),
      payload,
      blobs,
    });

  beforeEach(async () => {
    db = new TmsDriverDb(`tms-lost-${String(Math.random())}`);
    await claimLocalTrips(db, 'driver-1');
    now = T0;
    lost = new Map();
    uploads = [];
    send = vitest.fn<SyncTransport['sendEventsBatch']>((_, events) =>
      Promise.resolve({
        results: events.map((e) => ({ eventId: e.eventId, result: 'APPLIED', flags: [] })),
        serverTime: '2026-12-22T01:00:00Z',
        upgradeRequired: false,
      }),
    );
  });
  afterEach(async () => {
    await db.delete();
  });

  it('TC-105-U1 ảnh mất hẳn: sự kiện của nó bị cách ly, các sự kiện sau được gửi', async () => {
    await add('ev-1', 1, 'TASK_COMPLETED', { photoKeys: ['k1'] }, [photo('ev-1', 'k1')]);
    await add('ev-2', 2, 'TASK_COMPLETED', { photoKeys: ['k2'] }, [photo('ev-2', 'k2')]);
    await add('ev-3', 3, 'STOP_DEPARTED');
    lost.set('k1', new PhotoLostError('PHOTO_FORBIDDEN'));
    lost.set('k2', new PhotoLostError('PHOTO_UNREADABLE'));

    await sync();

    expect(sent().map((e) => e.eventId)).toEqual(['ev-3']);
    expect(await db.outbox.toArray()).toMatchObject([
      { eventId: 'ev-1', status: 'QUARANTINED', lastError: 'PHOTO_FORBIDDEN' },
      { eventId: 'ev-2', status: 'QUARANTINED', lastError: 'PHOTO_UNREADABLE' },
    ]);
    expect((await db.blobs.toArray()).map((b) => b.status)).toEqual(['FAILED', 'FAILED']);
  });

  it('TC-105-U2 lỗi tạm thời không bao giờ thành mất hẳn, dù bao nhiêu lần', async () => {
    await add('ev-1', 1, 'TASK_COMPLETED', { photoKeys: ['k1'] }, [photo('ev-1', 'k1')]);
    lost.set('k1', new TypeError('Failed to fetch'));
    for (let i = 0; i < 60; i += 1) {
      await sync();
      now += 300_000;
    }
    expect((await db.blobs.get('k1'))?.status).toBe('PENDING');
    expect((await db.outbox.get('ev-1'))?.status).toBe('PENDING');
  });

  it.each([
    ['photoKeys', 'TASK_COMPLETED', { photoKeys: ['k0', 'old'], captureFallbackKeys: ['old'] }],
    ['documentPhotoKeys', 'TASK_COMPLETED', { photoKeys: ['k0'], documentPhotoKeys: ['old'] }],
    ['signatureKey', 'TASK_COMPLETED', { photoKeys: ['k0'], signatureKey: 'old' }],
    ['odometerPhotoKey', 'TRIP_STARTED', { odometerKm: 10, odometerPhotoKey: 'old' }],
  ])(
    'TC-105-U3 chụp lại ảnh ở %s: gửi một lần với khoá mới, giờ giữ nguyên',
    async (_, type, payload) => {
      const event = await add('ev-1', 1, type, payload, [
        photo('ev-1', 'k0'),
        photo('ev-1', 'old'),
      ]);
      lost.set('old', new PhotoLostError('PHOTO_FORBIDDEN'));
      await sync();
      expect(sent()).toEqual([]);

      expect(await retakePhoto(db, 'old', photo('ev-1', 'new'))).toBe(true);
      await sync();

      expect(sent()).toHaveLength(1);
      expect(sent()[0]?.deviceTime).toBe(event.deviceTime);
      const text = JSON.stringify(sent()[0]?.payload);
      expect(text).toContain('"new"');
      expect(text).not.toContain('"old"');
      expect(await db.outbox.count()).toBe(0);
      expect(await db.blobs.count()).toBe(0);
    },
  );

  it('TC-105-U3 cờ chụp dự phòng đi theo ảnh mới', async () => {
    await add('ev-1', 1, 'TASK_COMPLETED', { photoKeys: ['old'], captureFallbackKeys: ['old'] }, [
      photo('ev-1', 'old'),
    ]);
    lost.set('old', new PhotoLostError('PHOTO_FORBIDDEN'));
    await sync();
    await retakePhoto(db, 'old', photo('ev-1', 'new'));
    expect((await db.outbox.get('ev-1'))?.payload).toEqual({ photoKeys: ['new'] });
  });

  it('TC-105-U3 mất hai ảnh: chỉ gửi khi đã chụp lại cả hai', async () => {
    await add('ev-1', 1, 'TASK_COMPLETED', { photoKeys: ['a', 'b'] }, [
      photo('ev-1', 'a'),
      photo('ev-1', 'b'),
    ]);
    lost.set('a', new PhotoLostError('PHOTO_FORBIDDEN'));
    lost.set('b', new PhotoLostError('PHOTO_FORBIDDEN'));
    await sync();
    await retakePhoto(db, 'a', photo('ev-1', 'a2'));
    await sync();
    expect(sent()).toEqual([]);
    await retakePhoto(db, 'b', photo('ev-1', 'b2'));
    await sync();
    expect(sent()[0]?.payload).toEqual({ photoKeys: ['a2', 'b2'] });
  });

  it('EP-003-R01 S3 từ chối mọi ảnh rồi chạy lại: bấm đồng bộ thì ảnh cũ được gửi, không phải chụp lại', async () => {
    for (let i = 1; i <= 5; i += 1) {
      const key = `k${String(i)}`;
      await add(`ev-${String(i)}`, i, 'TASK_COMPLETED', { photoKeys: [key] }, [
        photo(`ev-${String(i)}`, key),
      ]);
      lost.set(key, new PhotoLostError(i === 1 ? 'PHOTO_REFUSED' : 'PHOTO_FORBIDDEN'));
    }
    await sync();
    expect(sent()).toEqual([]);

    lost.clear();
    await sync();

    expect(sent().map((e) => e.eventId)).toEqual(['ev-1', 'ev-2', 'ev-3', 'ev-4', 'ev-5']);
    expect(await db.blobs.count()).toBe(0);
  });

  it('EP-003-R01 tự thử lại ảnh cũ tối đa mỗi giờ một lần, sự kiện khác vẫn được gửi', async () => {
    await add('ev-1', 1, 'TASK_COMPLETED', { photoKeys: ['k1'] }, [photo('ev-1', 'k1')]);
    lost.set('k1', new PhotoLostError('PHOTO_FORBIDDEN'));
    await sync('auto');
    for (let minute = 1; minute <= 119; minute += 1) {
      now = T0 + minute * 60_000;
      await add(`later-${String(minute)}`, 1 + minute, 'STOP_DEPARTED');
      await sync('auto');
    }
    expect(sent()).toHaveLength(119);
    expect(uploads).toHaveLength(2);

    lost.clear();
    now = T0 + 120 * 60_000;
    await sync('auto');
    expect(sent().at(-1)?.eventId).toBe('ev-1');
  });

  it('EP-003-R01 còn một ảnh hỏng thì sự kiện chưa được gửi; ảnh không đọc được thì không thử lại', async () => {
    await add('ev-1', 1, 'TASK_COMPLETED', { photoKeys: ['a', 'b'] }, [
      photo('ev-1', 'a'),
      photo('ev-1', 'b'),
    ]);
    lost.set('a', new PhotoLostError('PHOTO_FORBIDDEN'));
    lost.set('b', new PhotoLostError('PHOTO_UNREADABLE'));
    await sync();
    lost.clear();
    uploads = [];
    await sync();
    expect(uploads).toEqual(['a']);
    expect(sent()).toEqual([]);
    expect((await db.outbox.get('ev-1'))?.status).toBe('QUARANTINED');

    await retakePhoto(db, 'b', photo('ev-1', 'b2'));
    await sync();
    expect(sent()[0]?.payload).toEqual({ photoKeys: ['a', 'b2'] });
  });

  it('EP-003-R03 mạng treo: dừng tải ảnh ở lỗi đầu tiên, sự kiện trước ảnh vẫn được gửi', async () => {
    await add('before', 0, 'STOP_ARRIVED');
    for (let i = 1; i <= 10; i += 1) {
      const key = `k${String(i).padStart(2, '0')}`;
      await add(`ev-${String(i)}`, i, 'TASK_COMPLETED', { photoKeys: [key] }, [
        photo(`ev-${String(i)}`, key),
      ]);
      lost.set(key, new DOMException('The operation timed out', 'TimeoutError'));
    }
    await sync();
    expect(uploads).toEqual(['k01']);
    expect(sent().map((e) => e.eventId)).toEqual(['before']);
  });

  it('EP-003-R03 S3 trả lỗi cho một ảnh thì vẫn tải các ảnh khác', async () => {
    await add('ev-1', 1, 'TASK_COMPLETED', { photoKeys: ['k1'] }, [photo('ev-1', 'k1')]);
    await add('ev-2', 2, 'TASK_COMPLETED', { photoKeys: ['k2'] }, [photo('ev-2', 'k2')]);
    lost.set('k1', new S3UploadError(500));
    await sync();
    expect(uploads).toEqual(['k1', 'k2']);
  });

  it.each([
    ['S3 trả 500', new S3UploadError(500)],
    ['không tới được S3', new TypeError('Failed to fetch')],
  ])(
    'EP-003-R07 gửi lại ảnh bị từ chối mà %s: sự kiện khác đi ngay, mỗi giờ thử một lần',
    async (_, error) => {
      await add('ev-1', 1, 'TASK_COMPLETED', { photoKeys: ['k1'] }, [photo('ev-1', 'k1')]);
      lost.set('k1', new PhotoLostError('PHOTO_FORBIDDEN'));
      await sync('auto');
      lost.set('k1', error);
      uploads = [];

      for (let minute = 60; minute < 180; minute += 1) {
        now = T0 + minute * 60_000;
        await sync('auto');
        now += 5_000;
        await add(`later-${String(minute)}`, minute, 'STOP_ARRIVED');
        await sync('auto');
        expect(sent().at(-1)?.eventId).toBe(`later-${String(minute)}`);
      }
      expect(uploads).toHaveLength(2);
      expect((await db.outbox.get('ev-1'))?.status).toBe('QUARANTINED');

      lost.clear();
      now = T0 + 180 * 60_000;
      await sync('auto');
      expect(sent().at(-1)?.eventId).toBe('ev-1');
    },
  );

  it('EP-003-R07 mạng treo khi gửi lại nhiều ảnh bị từ chối: chỉ thử một ảnh mỗi giờ', async () => {
    for (const key of ['k1', 'k2', 'k3']) {
      await add(`ev-${key}`, 1, 'TASK_COMPLETED', { photoKeys: [key] }, [photo(`ev-${key}`, key)]);
      lost.set(key, new PhotoLostError('PHOTO_FORBIDDEN'));
    }
    await sync('auto');
    for (const key of lost.keys()) {
      lost.set(key, new DOMException('The operation timed out', 'TimeoutError'));
    }
    uploads = [];
    for (let minute = 60; minute < 120; minute += 1) {
      now = T0 + minute * 60_000;
      await sync('auto');
    }
    expect(uploads).toEqual(['k1']);
  });

  it('TC-105-U3 ảnh không hỏng thì không thay được', async () => {
    await add('ev-1', 1, 'TASK_COMPLETED', { photoKeys: ['k1'] }, [photo('ev-1', 'k1')]);
    expect(await retakePhoto(db, 'k1', photo('ev-1', 'new'))).toBe(false);
    expect(await db.blobs.toCollection().primaryKeys()).toEqual(['k1']);
  });
});

/** SHA-256 của đúng một byte 0. */
const SHA_OF_ZERO_BYTE = '6e340b9cffb37a989ca544e6bb780a2c78901d3fb33738768511a30617afa01d';

describe('Tải một ảnh lên S3 (EP-003-T04)', () => {
  let fetchMock: ReturnType<typeof vitest.fn<typeof fetch>>;
  let addressCount: number;
  const api = (status: number, body: unknown = { status, code: 'X' }) =>
    new Response(JSON.stringify(body), { status });

  /** Mỗi lần xin địa chỉ được một địa chỉ mới; `puts` là mã S3 trả ở từng lần PUT. */
  const s3Answers = (...puts: number[]) => {
    fetchMock.mockImplementation((url) => {
      if (url === '/api/v1/driver/uploads') {
        addressCount += 1;
        return Promise.resolve(
          api(200, { key: 'k1', url: `https://s3.test/${String(addressCount)}`, headers: {} }),
        );
      }
      return Promise.resolve(new Response(null, { status: puts.shift() ?? 200 }));
    });
  };
  const readable = (): LocalBlob => {
    const b = { ...photo('ev-1', 'k1'), sha256: SHA_OF_ZERO_BYTE };
    return {
      ...b,
      data: Object.assign(b.data, { arrayBuffer: () => Promise.resolve(new ArrayBuffer(1)) }),
    };
  };

  beforeEach(() => {
    addressCount = 0;
    fetchMock = vitest.fn<typeof fetch>();
    vitest.stubGlobal('fetch', fetchMock);
  });
  afterEach(() => {
    vitest.unstubAllGlobals();
  });

  it('S3 trả 403 ở hai địa chỉ mới: ảnh mất hẳn', async () => {
    s3Answers(403, 403);
    await expect(uploadBlobToS3(readable())).rejects.toThrow(PhotoLostError);
    expect(addressCount).toBe(2);
  });

  it('địa chỉ hết hạn: xin địa chỉ mới rồi tải được', async () => {
    s3Answers(403, 200);
    await expect(uploadBlobToS3(readable())).resolves.toBe('k1');
  });

  it.each([500, 503])('S3 trả %i: lỗi tạm thời', async (status) => {
    s3Answers(status);
    await expect(uploadBlobToS3(readable())).rejects.not.toBeInstanceOf(PhotoLostError);
  });

  it.each([400, 413, 422])('xin địa chỉ bị trả %i: ảnh mất hẳn', async (status) => {
    fetchMock.mockResolvedValue(api(status));
    await expect(uploadBlobToS3(readable())).rejects.toThrow(PhotoLostError);
  });

  it.each([401, 426, 500, 503])('xin địa chỉ bị trả %i: lỗi tạm thời', async (status) => {
    fetchMock.mockResolvedValue(api(status));
    await expect(uploadBlobToS3(readable())).rejects.not.toBeInstanceOf(PhotoLostError);
  });

  it('EP-003-R02 dữ liệu ảnh khác mã SHA-256 lúc chụp: ảnh mất hẳn, không gọi máy chủ', async () => {
    s3Answers(400);
    await expect(uploadBlobToS3({ ...readable(), sha256: 'b'.repeat(64) })).rejects.toThrow(
      'PHOTO_UNREADABLE',
    );
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('EP-003-R02 S3 trả 400 khi dữ liệu nguyên vẹn (mạng chậm): lỗi tạm thời', async () => {
    s3Answers(400);
    await expect(uploadBlobToS3(readable())).rejects.toThrow(S3UploadError);
  });

  it('không đọc được dữ liệu ảnh trên máy: ảnh mất hẳn, không gọi máy chủ', async () => {
    const b = photo('ev-1', 'k1');
    Object.assign(b.data, {
      arrayBuffer: () => Promise.reject(new DOMException('x', 'NotReadableError')),
    });
    await expect(uploadBlobToS3(b)).rejects.toThrow('PHOTO_UNREADABLE');
    expect(fetchMock).not.toHaveBeenCalled();
  });
});
