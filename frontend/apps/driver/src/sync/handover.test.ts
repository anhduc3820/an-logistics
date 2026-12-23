import 'fake-indexeddb/auto';
import { ApiError } from '@tms/api-client';
import { afterEach, beforeEach, describe, expect, it, vi as vitest } from 'vitest';
import {
  type DriverClientLogEntry,
  type DriverEventItemPayload,
  type DriverEventsBatchOutcome,
  type DriverTripsPage,
  S3UploadError,
} from '../api/driverApi.js';
import { type LocalBlob, recordDriverAction, TmsDriverDb } from '../db/driverDb.js';
import { claimLocalTrips, forgetSession } from '../session/sessionCache.js';
import { stopFixture, taskFixture, tripFixture } from '../trips/fixtures.js';
import { retakePhoto } from '../trips/photoRetake.js';
import { PhotoLostError } from './photoUpload.js';
import { DriverSyncEngine, type SyncTransport } from './syncEngine.js';

const http = (status: number) => new ApiError({ status, code: 'X' });
const T0 = Date.parse('2026-12-23T01:00:00Z');
type Answer = 'APPLIED' | 'NO_RESULT' | Error | { rejected: string };

describe('Bàn giao việc không gửi được cho văn phòng (EP-004-T03)', () => {
  let db: TmsDriverDb;
  let now: number;
  /** Câu trả lời của máy chủ theo mã sự kiện; không có thì nhận. */
  let answers: Record<string, Answer>;
  let upgradeRequired: boolean;
  let intake: (ids: string[]) => string[];
  let upload: (blob: LocalBlob) => Promise<string>;
  let trips: DriverTripsPage | null;
  let calls: string[];
  /** Khoá ảnh văn phòng đang giữ theo mã sự kiện, sau lần báo gần nhất. */
  let officeKeys: Record<string, unknown>;
  let logs: DriverClientLogEntry[];
  const onUpgradeRequired = vitest.fn();
  const onUnauthorized = vitest.fn();

  const batch = (events: DriverEventItemPayload[]): Promise<DriverEventsBatchOutcome> => {
    calls.push(`batch:${events.map((e) => e.eventId).join(',')}`);
    const failure = events.map((e) => answers[e.eventId]).find((a) => a instanceof Error);
    if (failure instanceof Error) {
      return Promise.reject(failure);
    }
    if (events.some((e) => answers[e.eventId] === 'NO_RESULT')) {
      return Promise.resolve({ results: [], serverTime: '', upgradeRequired });
    }
    return Promise.resolve({
      results: events.map((e) => {
        const answer = answers[e.eventId];
        return typeof answer === 'object' && 'rejected' in answer
          ? {
              eventId: e.eventId,
              result: 'REJECTED' as const,
              flags: [],
              reasonCode: answer.rejected,
            }
          : { eventId: e.eventId, result: 'APPLIED' as const, flags: [] };
      }),
      serverTime: '',
      upgradeRequired,
    });
  };
  const transport = (): SyncTransport => ({
    sendEventsBatch: (_, events) => batch(events),
    sendClientLogs: (_, entries) => {
      logs.push(...entries);
      return Promise.resolve();
    },
    fetchDriverTrips: () => Promise.resolve(trips),
    uploadBlob: (blob) => {
      calls.push(`photo:${blob.eventId}`);
      return upload(blob);
    },
    reportUndeliverable: (_, events) => {
      calls.push(`report:${events.map((e) => `${e.eventId}=${e.reasonCode}`).join(',')}`);
      events.forEach((e) => (officeKeys[e.eventId] = e.payload?.['photoKeys']));
      return Promise.resolve().then(() => intake(events.map((e) => e.eventId)));
    },
  });
  const engine = () =>
    new DriverSyncEngine(
      db,
      transport(),
      { onUpgradeRequired, onUnauthorized },
      { now: () => now, random: () => 0 },
    );

  const id = (i: number) => `ev-${String(i).padStart(2, '0')}`;
  const blobOf = (eventId: string, blobId = `blob-${eventId}`): LocalBlob => ({
    blobId,
    eventId,
    mimeType: 'image/jpeg',
    data: new Blob(['x']),
    status: 'PENDING',
    s3Key: `key/${blobId}`,
    createdAt: T0,
  });
  let second = 0;
  const add = (
    eventId: string,
    type = 'STOP_ARRIVED',
    extra: Partial<Parameters<typeof recordDriverAction>[1]> = {},
  ) =>
    recordDriverAction(db, {
      eventId,
      type,
      deviceTime: new Date(T0 + (second += 1) * 1000).toISOString(),
      ...extra,
    });
  const addPhoto = (eventId: string, type = 'TASK_COMPLETED') =>
    add(eventId, type, {
      payload: { photoKeys: [`key/blob-${eventId}`] },
      blobs: [blobOf(eventId)],
    });
  const addMany = async (count: number) => {
    for (let i = 0; i < count; i += 1) {
      await add(id(i));
    }
  };
  const left = async () =>
    (await db.outbox.orderBy('eventId').toArray()).map((e) => `${e.eventId}:${e.status}`);
  const reports = () => calls.filter((c) => c.startsWith('report:'));

  beforeEach(async () => {
    db = new TmsDriverDb(`tms-handover-${String(Math.random())}`);
    await claimLocalTrips(db, 'driver-a');
    now = T0;
    second = 0;
    answers = {};
    upgradeRequired = false;
    intake = (ids) => ids;
    upload = (blob) => Promise.resolve(blob.s3Key ?? '');
    trips = null;
    calls = [];
    officeKeys = {};
    logs = [];
    onUpgradeRequired.mockReset();
    onUnauthorized.mockReset();
  });
  afterEach(async () => {
    await db.delete();
  });

  it('TC-103-U1 chỉ xoá việc được xác nhận, kèm ảnh của nó; gửi đúng lý do của máy chủ', async () => {
    await addPhoto('ev-1');
    await addPhoto('ev-2');
    await add('ev-3');
    answers = { 'ev-1': { rejected: 'PROOF_REQUIRED' }, 'ev-2': { rejected: 'BAD' } };
    intake = () => ['ev-1', 'la'];
    await engine().syncNow();

    expect(reports()).toEqual(['report:ev-1=PROOF_REQUIRED,ev-2=BAD']);
    expect(await left()).toEqual(['ev-2:REJECTED']);
    expect((await db.blobs.toArray()).map((b) => b.eventId)).toEqual(['ev-2']);
  });

  it('máy chủ cũ chưa có đường bàn giao (404): giữ như trước, đăng xuất vẫn bị chặn', async () => {
    await add('ev-1');
    answers = { 'ev-1': { rejected: 'BAD' } };
    intake = () => {
      throw http(404);
    };
    expect(await engine().syncForLogout(false)).toEqual({ state: 'BLOCKED' });
    expect(await left()).toEqual(['ev-1:REJECTED']);
  });

  it('văn phòng chưa nhận được thì lượt tự động không gọi lại mỗi 20 giây', async () => {
    await add('ev-1');
    answers = { 'ev-1': { rejected: 'BAD' } };
    intake = () => {
      throw http(500);
    };
    const e = engine();
    await e.syncNow();
    now += 20_000;
    await e.syncNow();
    expect(reports()).toHaveLength(1);
    now += 300_000;
    await e.syncNow();
    expect(reports()).toHaveLength(2);
  });

  it('TC-103-U3 mất ảnh: báo một lần, ở lại máy, chụp lại thì gửi bình thường', async () => {
    await addPhoto('ev-1');
    upload = () => Promise.reject(new PhotoLostError('PHOTO_UNREADABLE'));
    await engine().syncNow();
    now += 600_000;
    await engine().syncNow();
    expect(reports()).toEqual(['report:ev-1=PHOTO_UNREADABLE']);
    expect(await left()).toEqual(['ev-1:QUARANTINED']);

    upload = (blob) => Promise.resolve(blob.s3Key ?? '');
    expect(await retakePhoto(db, 'blob-ev-1', blobOf('ev-1', 'blob-new'))).toBe(true);
    await engine().syncNow();
    expect(await left()).toEqual([]);
    expect(calls).toContain('batch:ev-1');
    expect(reports()).toHaveLength(1);
  });

  it('TC-103-U4 việc đã bàn giao vẫn hiện là xong sau khi kéo chuyến, và mất cùng chuyến', async () => {
    const trip = tripFixture({
      stops: [stopFixture({ status: 'IN_SERVICE', tasks: [taskFixture()] })],
    });
    const stop = trip.stops[0];
    const task = stop?.tasks[0];
    if (!stop || !task) throw new Error('fixture');
    trips = { trips: [trip], visibleTripIds: [trip.id], nextCursor: '1' };
    await engine().syncNow();
    await add('ev-1', 'TASK_COMPLETED', { tripId: trip.id, stopId: stop.id, stopTaskId: task.id });
    await add('ev-2');
    answers = { 'ev-1': http(422) };
    await engine().syncNow();

    expect(await left()).toEqual([]);
    expect((await db.tasks.get(task.id))?.status).toBe('DONE');
    expect((await db.stops.get(stop.id))?.status).toBe('DONE');

    trips = { trips: [], visibleTripIds: [], nextCursor: '2' };
    await engine().syncNow();
    expect(await db.handedOver.count()).toBe(0);
  });

  it.each([
    ['SOS', 'SOS_RAISED', 'HTTP_500'],
    ['sự kiện thường', 'STOP_ARRIVED', 'NOT_ACCEPTED'],
  ])('TC-103-U5 %s bị máy chủ trả 500: đăng xuất được sau một lượt', async (_, type, reason) => {
    await add('ev-1', type);
    answers = { 'ev-1': http(500) };
    expect(await engine().syncForLogout(false)).toEqual({ state: 'READY', left: 0, sos: false });
    expect(reports()).toEqual([`report:ev-1=${reason}`]);
    expect(await left()).toEqual([]);
  });

  it.each(['SOS_RAISED', 'STOP_ARRIVED'])(
    'TC-103-U5 %s bị 503: phải chờ mạng, không bàn giao',
    async (type) => {
      await add('ev-1', type);
      answers = { 'ev-1': http(503) };
      expect(await engine().syncForLogout(true)).toEqual({ state: 'WAITING' });
      expect(reports()).toEqual([]);
      expect(await left()).toEqual(['ev-1:PENDING']);
    },
  );

  it('TC-103-U5 kết ca bị từ chối: vẫn biết sau khi đã bàn giao, kể cả khi lượt khác đang chạy', async () => {
    await add('ev-end', 'SHIFT_ENDED');
    answers = { 'ev-end': { rejected: 'TRIP_IN_PROGRESS' } };
    const e = engine();
    void e.syncNow();
    await e.syncAndWait();
    expect(await left()).toEqual([]);
    expect(e.wasRefused('ev-end')).toBe(true);
  });

  it('TC-103-U6 vị trí bị từ chối: xoá, chỉ báo số lượng, không toạ độ; vị trí còn chờ thì giữ', async () => {
    const samples = [
      { lat: 10.7769, lng: 106.7009 },
      { lat: 10.777, lng: 106.701 },
    ];
    await add('ev-1', 'LOCATION_SAMPLES', { payload: { samples } });
    await addPhoto('ev-2');
    await add('ev-3', 'LOCATION_SAMPLES', { payload: { samples } });
    answers = { 'ev-1': { rejected: 'SHIFT_REQUIRED' }, 'ev-3': { rejected: 'SHIFT_REQUIRED' } };
    upload = () => Promise.reject(new TypeError('Failed to fetch'));
    await engine().syncNow();

    expect(await left()).toEqual(['ev-2:PENDING', 'ev-3:PENDING']);
    expect(reports()).toEqual([]);
    expect(logs).toHaveLength(1);
    expect(logs[0]).toMatchObject({ code: 'DRIVER_LOCATION_SAMPLES_DROPPED' });
    expect(logs[0]?.message).toContain('2');
    expect(logs[0]?.message).toContain('SHIFT_REQUIRED');
    expect(JSON.stringify(logs)).not.toMatch(/10\.77|106\.70/);
  });

  it('TC-103-U7 thiếu ảnh bắt đầu chuyến, SOS bị từ chối: báo ngay một lần, ở lại, gửi sau khi chụp lại', async () => {
    await addPhoto('ev-start', 'TRIP_STARTED');
    await add('ev-sos', 'SOS_RAISED');
    answers = { 'ev-sos': { rejected: 'SHIFT_REQUIRED' } };
    upload = () => Promise.reject(new PhotoLostError('PHOTO_UNREADABLE'));
    await engine().syncNow();
    expect(calls.slice(0, 2)).toEqual(['batch:ev-sos', 'report:ev-sos=SHIFT_REQUIRED']);
    await engine().syncNow('manual');
    expect(reports().filter((r) => r.includes('ev-sos'))).toHaveLength(1);
    expect(await left()).toEqual(['ev-sos:PENDING', 'ev-start:QUARANTINED']);

    answers = {};
    upload = (blob) => Promise.resolve(blob.s3Key ?? '');
    await retakePhoto(db, 'blob-ev-start', blobOf('ev-start', 'blob-new'));
    await engine().syncNow('manual');
    expect(await left()).toEqual([]);
  });

  it('TC-103-U8 mọi lô trả 500 và một ảnh không xin được địa chỉ: hỏi bỏ ảnh, đồng ý thì đăng xuất được', async () => {
    await addMany(10);
    await addPhoto('ev-photo');
    await add('ev-z');
    for (const ev of await db.outbox.toArray()) answers[ev.eventId] = http(500);
    upload = () => Promise.reject(http(500));
    expect(await engine().syncForLogout(false)).toEqual({ state: 'PHOTOS', count: 1 });
    expect((await left()).length).toBe(12);
    expect(await engine().syncForLogout(true)).toEqual({ state: 'READY', left: 0, sos: false });
    expect(await left()).toEqual([]);
    expect(await db.blobs.count()).toBe(0);
  });

  it('TC-103-U8 kho ảnh lỗi thì chờ, kể cả khi tài xế chịu bỏ ảnh', async () => {
    await addPhoto('ev-photo');
    upload = () => Promise.reject(new S3UploadError(500));
    expect(await engine().syncForLogout(true)).toEqual({ state: 'WAITING' });
    expect(await left()).toEqual(['ev-photo:PENDING']);
    expect(await db.blobs.count()).toBe(1);
  });

  it('ảnh hỏng đã báo văn phòng: đăng xuất phải hỏi, đồng ý thì xoá mà không báo lần nữa', async () => {
    await addPhoto('ev-1');
    upload = () => Promise.reject(new PhotoLostError('PHOTO_UNREADABLE'));
    await engine().syncNow();
    expect(await engine().syncForLogout(false)).toEqual({ state: 'PHOTOS', count: 1 });
    expect(await engine().syncForLogout(true)).toMatchObject({ state: 'READY', left: 0 });
    expect(await left()).toEqual([]);
    expect(reports()).toHaveLength(1);
  });

  it.each<[string, Answer]>([
    ['bị cách ly', http(422)],
    ['bị từ chối', { rejected: 'BAD' }],
  ])(
    'đã báo vì mất ảnh, chụp lại xong thì %s: văn phòng có ảnh mới rồi mới rời máy',
    async (_, answer) => {
      await addPhoto('ev-1');
      upload = () => Promise.reject(new PhotoLostError('PHOTO_UNREADABLE'));
      await engine().syncNow();
      upload = (blob) => Promise.resolve(blob.s3Key ?? '');
      await retakePhoto(db, 'blob-ev-1', blobOf('ev-1', 'blob-new'));
      await add('ev-2');
      answers = { 'ev-1': answer };
      await engine().syncNow('manual');
      expect(officeKeys['ev-1']).toEqual(['key/blob-new']);
      expect(await left()).toEqual([]);
    },
  );

  it('chụp lại một ảnh đúng lúc đang báo: bản cũ được xác nhận không tính cho nội dung mới', async () => {
    await add('ev-1', 'TASK_COMPLETED', {
      payload: { photoKeys: ['key/a', 'key/b'] },
      blobs: [blobOf('ev-1', 'a'), blobOf('ev-1', 'b')],
    });
    upload = () => Promise.reject(new PhotoLostError('PHOTO_UNREADABLE'));
    const base = transport();
    let retaken = false;
    const racing = new DriverSyncEngine(
      db,
      {
        ...base,
        reportUndeliverable: async (deviceId, events) => {
          if (!retaken) {
            retaken = true;
            await retakePhoto(db, 'a', blobOf('ev-1', 'a2'));
          }
          return (await base.reportUndeliverable?.(deviceId, events)) ?? [];
        },
      },
      {},
      { now: () => now, random: () => 0 },
    );
    await racing.syncNow();
    expect(officeKeys['ev-1']).toEqual(['key/a', 'key/b']);
    await racing.syncNow('manual');
    expect(officeKeys['ev-1']).toEqual(['key/a2', 'key/b']);
  });

  it.each<[string, Answer, string]>([
    ['INTERNAL_ERROR', { rejected: 'INTERNAL_ERROR' }, 'INTERNAL_ERROR'],
    ['500', http(500), 'HTTP_500'],
    ['400', http(400), 'HTTP_400'],
    ['không có kết quả', 'NO_RESULT', 'NO_RESULT'],
  ])('TC-103-U9 SOS nhận %s: báo một lần trong lượt đó, vẫn chờ gửi', async (_, answer, reason) => {
    await add('ev-sos', 'SOS_RAISED');
    answers = { 'ev-sos': answer };
    await engine().syncNow();
    now += 20_000;
    await engine().syncNow();
    expect(reports()).toEqual([`report:ev-sos=${reason}`]);
    expect(await left()).toEqual(['ev-sos:PENDING']);
  });

  it('TC-103-U9 SOS nhận 503 hoặc mất mạng: không báo; văn phòng chưa xác nhận thì báo lại', async () => {
    await add('ev-sos', 'SOS_RAISED');
    answers = { 'ev-sos': http(503) };
    await engine().syncNow('manual');
    answers = { 'ev-sos': new TypeError('Failed to fetch') };
    await engine().syncNow('manual');
    expect(reports()).toEqual([]);

    answers = { 'ev-sos': http(500) };
    intake = () => [];
    await engine().syncNow('manual');
    await engine().syncNow('manual');
    expect(reports()).toHaveLength(2);
  });

  it('TC-103-U10 đăng xuất khi lượt khác đang giữ khoá thì đợi lượt đó', async () => {
    await addPhoto('ev-1');
    let release: () => void = () => undefined;
    upload = (blob) =>
      new Promise((resolve) => {
        release = () => {
          resolve(blob.s3Key ?? '');
        };
      });
    const e = engine();
    const running = e.syncNow();
    await vitest.waitFor(() => {
      expect(calls).toContain('photo:ev-1');
    });
    const logout = e.syncForLogout(false);
    release();
    await running;
    expect(await logout).toEqual({ state: 'READY', left: 0, sos: false });
    expect(calls.filter((c) => c === 'batch:ev-1')).toHaveLength(1);
  });

  it('TC-103-U10 phải cập nhật ứng dụng: không bàn giao gì', async () => {
    await addMany(2);
    answers = { [id(0)]: { rejected: 'BAD' } };
    upgradeRequired = true;
    expect(await engine().syncForLogout(true)).toEqual({ state: 'STOPPED' });
    expect(onUpgradeRequired).toHaveBeenCalled();
    expect(reports()).toEqual([]);
    expect(await left()).toEqual([`${id(0)}:REJECTED`]);
  });

  it.each<[string, Answer]>([
    ['500', http(500)],
    ['không có kết quả', 'NO_RESULT'],
  ])('TC-103-U10 một trong mười sự kiện nhận %s: chỉ bàn giao đúng nó', async (_, answer) => {
    await addMany(10);
    answers = { [id(4)]: answer };
    expect(await engine().syncForLogout(false)).toMatchObject({ state: 'READY', left: 0 });
    expect(reports()).toHaveLength(1);
    expect(reports()[0]).toMatch(new RegExp(`^report:${id(4)}=[A-Z0-9_]+$`));
  });

  it('TC-103-U10 60 sự kiện cần hai yêu cầu', async () => {
    await addMany(60);
    for (const ev of await db.outbox.toArray()) answers[ev.eventId] = { rejected: 'BAD' };
    expect(await engine().syncForLogout(false)).toMatchObject({ state: 'READY', left: 0 });
    expect(reports()).toHaveLength(2);
  });

  it('TC-103-U11 sự kiện trước kẹt ảnh: SOS bị từ chối được báo một lần, trước khi tải ảnh', async () => {
    await addPhoto('ev-1');
    await add('ev-sos', 'SOS_RAISED');
    answers = { 'ev-sos': { rejected: 'SHIFT_REQUIRED' } };
    upload = () => Promise.reject(new TypeError('Failed to fetch'));
    await engine().syncNow('manual');
    await engine().syncNow('manual');
    expect(calls.slice(0, 3)).toEqual([
      'batch:ev-sos',
      'report:ev-sos=SHIFT_REQUIRED',
      'photo:ev-1',
    ]);
    expect(reports()).toHaveLength(1);
  });

  it('TC-103-U11 phải cập nhật: thử cả hai SOS và báo cái bị từ chối trước khi hiện màn hình', async () => {
    await add('ev-s1', 'SOS_RAISED');
    await add('ev-s2', 'SOS_RAISED');
    answers = { 'ev-s1': { rejected: 'SHIFT_REQUIRED' }, 'ev-s2': { rejected: 'SHIFT_REQUIRED' } };
    upgradeRequired = true;
    onUpgradeRequired.mockImplementation(() => calls.push('screen'));
    await engine().syncNow();
    expect(calls).toEqual([
      'batch:ev-s1',
      'report:ev-s1=SHIFT_REQUIRED',
      'batch:ev-s2',
      'report:ev-s2=SHIFT_REQUIRED',
      'screen',
    ]);
  });

  it.each<[string, () => string[]]>([
    [
      'trả 500',
      () => {
        throw http(500);
      },
    ],
    ['chỉ xác nhận một phần', () => ['ev-1']],
  ])(
    'TC-103-U12 văn phòng %s: vẫn đăng xuất được, phần còn lại chờ người đó',
    async (_, answer) => {
      await add('ev-1');
      await addPhoto('ev-2');
      await add('ev-sos', 'SOS_RAISED');
      answers = {
        'ev-1': { rejected: 'BAD' },
        'ev-2': { rejected: 'BAD' },
        'ev-sos': http(500),
      };
      intake = answer;
      const check = await engine().syncForLogout(false);
      const remaining = await left();
      expect(check).toEqual({ state: 'READY', left: remaining.length, sos: true });
      expect(remaining).toEqual(expect.arrayContaining(['ev-2:REJECTED', 'ev-sos:PENDING']));
      expect(await db.blobs.count()).toBe(1);

      await forgetSession(db);
      await claimLocalTrips(db, 'driver-b');
      calls = [];
      intake = (ids) => ids;
      await engine().syncNow();
      expect(calls).toEqual([]);

      await forgetSession(db);
      await claimLocalTrips(db, 'driver-a');
      await engine().syncNow();
      expect(await left()).toEqual(['ev-sos:PENDING']);
      expect(reports().join()).toContain('ev-2=BAD');
      expect(reports().join()).toContain('ev-sos=HTTP_500');
    },
  );

  it('TC-103-U12 văn phòng trả 503: chờ mạng', async () => {
    await add('ev-1');
    answers = { 'ev-1': { rejected: 'BAD' } };
    intake = () => {
      throw http(503);
    };
    expect(await engine().syncForLogout(false)).toEqual({ state: 'WAITING' });
  });

  it('TC-103-U13 màn hình cập nhật: chỉ gửi SOS của người đang đăng nhập, bị từ chối thì báo một lần', async () => {
    await claimLocalTrips(db, 'driver-b');
    await add('ev-other', 'SOS_RAISED');
    await claimLocalTrips(db, 'driver-a');
    await add('ev-1');
    await add('ev-sos', 'SOS_RAISED');
    upgradeRequired = true;
    const e = engine();
    answers = { 'ev-sos': http(503) };
    await e.sendWaitingSos();
    answers = { 'ev-sos': { rejected: 'SHIFT_REQUIRED' } };
    await e.sendWaitingSos();
    await e.sendWaitingSos();
    expect(calls).toEqual(['batch:ev-sos', 'batch:ev-sos', 'report:ev-sos=SHIFT_REQUIRED']);
  });

  it('TC-103-U14 xin địa chỉ ảnh nhận 426: hiện màn hình cập nhật, không hỏi bỏ ảnh, giữ nguyên', async () => {
    await add('ev-0');
    await addPhoto('ev-1');
    upload = () => Promise.reject(http(426));
    expect(await engine().syncForLogout(false)).toEqual({ state: 'STOPPED' });
    expect(onUpgradeRequired).toHaveBeenCalledTimes(1);
    expect(reports()).toEqual([]);
    expect(await left()).toEqual(['ev-1:PENDING']);
    expect(await db.blobs.count()).toBe(1);
  });

  describe('sự kiện không rõ của ai (EP-004-R01)', () => {
    const addOwnerless = async (eventId: string, blobs: LocalBlob[] = []) => {
      const event = await add(eventId, 'TASK_COMPLETED', {
        payload: { photoKeys: blobs.map((b) => b.s3Key) },
        blobs,
      });
      await db.outbox.put({
        ...event,
        ownerUserId: null,
        status: 'QUARANTINED',
        lastError: 'OWNER_UNKNOWN',
      });
    };
    const batches = () => calls.filter((c) => c.startsWith('batch:'));

    it('báo văn phòng, tải ảnh rồi mới xoá; không bao giờ gửi theo lô', async () => {
      await addOwnerless('ev-1', [blobOf('ev-1')]);
      await engine().syncNow();
      expect(calls).toEqual(['report:ev-1=OWNER_UNKNOWN', 'photo:ev-1']);
      expect(await left()).toEqual([]);
      expect(await db.blobs.count()).toBe(0);
      expect(await db.handedOver.count()).toBe(0);
    });

    it('văn phòng chưa xác nhận thì giữ, chưa tải ảnh, thử lại sau 5 phút', async () => {
      await addOwnerless('ev-1', [blobOf('ev-1')]);
      intake = () => [];
      const e = engine();
      await e.syncNow();
      now += 20_000;
      await e.syncNow();
      expect(calls).toEqual(['report:ev-1=OWNER_UNKNOWN']);
      expect(await left()).toEqual(['ev-1:QUARANTINED']);
      intake = (ids) => ids;
      now += 300_000;
      await e.syncNow();
      expect(await left()).toEqual([]);
      expect(batches()).toEqual([]);
    });

    it('kho ảnh lỗi hoặc từ chối: giữ sự kiện và ảnh, không báo lần hai; ảnh hỏng hẳn thì thôi', async () => {
      await addOwnerless('ev-1', [blobOf('ev-1')]);
      upload = () => Promise.reject(new S3UploadError(503));
      await engine().syncNow();
      upload = () => Promise.reject(new PhotoLostError('PHOTO_FORBIDDEN'));
      await engine().syncNow();
      expect(await left()).toEqual(['ev-1:QUARANTINED']);
      expect(await db.blobs.count()).toBe(1);
      upload = () => Promise.reject(new PhotoLostError('PHOTO_UNREADABLE'));
      await engine().syncNow();
      expect(await left()).toEqual([]);
      expect(reports()).toHaveLength(1);
    });

    it('mất mạng khi tải ảnh: dừng ở ảnh đầu tiên', async () => {
      await addOwnerless('ev-1', [blobOf('ev-1')]);
      await addOwnerless('ev-2', [blobOf('ev-2')]);
      upload = () => Promise.reject(new TypeError('Failed to fetch'));
      await engine().syncNow();
      expect(calls.filter((c) => c.startsWith('photo:'))).toEqual(['photo:ev-1']);
      expect(await left()).toEqual(['ev-1:QUARANTINED', 'ev-2:QUARANTINED']);
    });

    it('không chặn đăng xuất và không cản việc của người đang đăng nhập', async () => {
      await addOwnerless('ev-1', [blobOf('ev-1')]);
      await add('ev-2');
      intake = () => {
        throw http(503);
      };
      expect(await engine().syncForLogout(false)).toMatchObject({ state: 'READY', left: 0 });
      expect(await left()).toEqual(['ev-1:QUARANTINED']);
      await claimLocalTrips(db, 'driver-a');
      await add('ev-3');
      await engine().syncNow();
      expect(batches()).toEqual(['batch:ev-2', 'batch:ev-3']);
      expect(await left()).toEqual(['ev-1:QUARANTINED']);
    });
  });

  it('không còn việc gì thì đăng xuất được ngay, không gọi máy chủ', async () => {
    expect(await engine().syncForLogout(false)).toEqual({ state: 'READY', left: 0, sos: false });
    expect(calls).toEqual([]);
  });

  it('phiên hết hạn giữa lúc đăng xuất: dừng, giữ mọi việc', async () => {
    await add('ev-1');
    answers = { 'ev-1': http(401) };
    expect(await engine().syncForLogout(false)).toEqual({ state: 'STOPPED' });
    expect(onUnauthorized).toHaveBeenCalled();
    expect(await left()).toEqual(['ev-1:PENDING']);
  });
});
