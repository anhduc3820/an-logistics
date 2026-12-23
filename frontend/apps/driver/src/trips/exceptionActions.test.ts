import 'fake-indexeddb/auto';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { type LocalBlob, TmsDriverDb } from '../db/driverDb.js';
import {
  completeTrip,
  failTask,
  parseQuantity,
  raiseSos,
  reportIncident,
  reportTaskIssue,
} from './exceptionActions.js';
import { stopFixture, taskFixture, tripFixture } from './fixtures.js';
import { applyTripsPage } from './tripStore.js';
import { claimLocalTrips } from '../session/sessionCache.js';

const photo = (id: string): LocalBlob => ({
  blobId: id,
  eventId: 'ev-1',
  data: new Blob(['x'], { type: 'image/jpeg' }),
  mimeType: 'image/jpeg',
  sha256: 'a'.repeat(64),
  s3Key: `pod/c/2026/12/ev-1/${id}.jpg`,
  status: 'PENDING',
  captureFallback: false,
  createdAt: 1,
});
const task = taskFixture({
  requiredPhotos: 1,
  signatureRequired: false,
  recipientNameRequired: false,
});
const target = { tripId: 'trip-1', stopId: 'stop-1', task };
const issue = {
  eventId: 'ev-1',
  issueType: 'SHORT' as const,
  reasonCode: 'R1',
  note: ' ',
  items: [{ orderItemId: 'item-1', expectedQty: 10, actualQty: 8 }],
  recipientName: '',
  photos: [photo('p1')],
  signature: null,
  documentPhotos: [],
  paperworkCollected: false,
};

describe('Ngoại lệ, kết thúc chuyến, sự cố và SOS trên máy (DRV-06, DRV-07, DRV-08)', () => {
  let db: TmsDriverDb;

  beforeEach(async () => {
    db = new TmsDriverDb(`tms-exceptions-${String(Math.random())}`);
    await claimLocalTrips(db, 'driver-1');
    const trip = tripFixture({
      status: 'IN_PROGRESS',
      stops: [stopFixture({ status: 'IN_SERVICE', tasks: [task] })],
    });
    await applyTripsPage(db, { trips: [trip], visibleTripIds: [trip.id], nextCursor: 'c1' });
  });
  afterEach(async () => {
    await db.delete();
  });

  it('BR13_ghiNgoaiLe_dongViecVaDiem_voiSoThucTe', async () => {
    await reportTaskIssue(db, target, issue, null);

    const [ev] = await db.outbox.toArray();
    expect(ev?.type).toBe('TASK_ISSUE_REPORTED');
    expect(ev?.payload).toMatchObject({
      issueType: 'SHORT',
      reasonCode: 'R1',
      items: issue.items,
      photoKeys: [photo('p1').s3Key],
    });
    expect(ev?.payload).not.toHaveProperty('note');
    expect((await db.tasks.get(task.id))?.status).toBe('DONE_WITH_ISSUES');
    expect((await db.stops.get('stop-1'))?.status).toBe('DONE_WITH_ISSUES');
  });

  it('BR13_soThucTe_docTheoKieuVietNam_toiDaBaSoLe', () => {
    expect(parseQuantity('1.000')).toBe(1000);
    expect(parseQuantity('1.000,5')).toBe(1000.5);
    expect(parseQuantity('8,125')).toBe(8.125);
    expect(parseQuantity('-1')).toBeNull();
    expect(parseQuantity('1,2345')).toBeNull();
    expect(parseQuantity('abc')).toBeNull();
  });

  it('BR13_ngoaiLeThuHai_khongDoiLaiBangChung', async () => {
    const closed = { ...target, task: { ...task, status: 'DONE_WITH_ISSUES' as const } };

    await reportTaskIssue(db, closed, { ...issue, photos: [] }, null);

    expect(await db.outbox.count()).toBe(1);
  });

  it('BR12_ngoaiLeThieuAnhBatBuoc_khongGhi', async () => {
    await expect(reportTaskIssue(db, target, { ...issue, photos: [] }, null)).rejects.toThrow(
      'PROOF_REQUIRED',
    );
    expect(await db.outbox.count()).toBe(0);
  });

  it('BR06_giaoThatBai_canAnh_vaDanhDauDiemThatBai', async () => {
    const input = {
      eventId: 'ev-1',
      reasonCode: 'F1',
      failureParty: 'CUSTOMER' as const,
      note: '',
      photos: [] as LocalBlob[],
    };
    await expect(failTask(db, target, input, null)).rejects.toThrow('PHOTO_REQUIRED');

    await failTask(db, target, { ...input, photos: [photo('p1')] }, null);

    const [ev] = await db.outbox.toArray();
    expect(ev?.type).toBe('TASK_FAILED');
    expect(ev?.payload).toMatchObject({ failureParty: 'CUSTOMER', reasonCode: 'F1' });
    expect((await db.stops.get('stop-1'))?.status).toBe('FAILED');
  });

  /** Hai đơn: đơn 1 có điểm lấy và giao riêng; điểm giao chung còn chứa việc giao của đơn 2. */
  const givenPickups = async (...pickupIds: string[]) => {
    const trip = tripFixture({
      status: 'IN_PROGRESS',
      stops: [
        ...pickupIds.map((id, i) =>
          stopFixture({
            id: `stop-${id}`,
            seq: i + 1,
            status: 'IN_SERVICE',
            tasks: [taskFixture({ id, orderId: 'order-1', type: 'PICKUP', status: 'PENDING' })],
          }),
        ),
        stopFixture({
          id: 'stop-own',
          seq: 8,
          status: 'PENDING',
          tasks: [
            taskFixture({ id: 'own', orderId: 'order-1', type: 'DELIVERY', status: 'PENDING' }),
          ],
        }),
        stopFixture({
          id: 'stop-shared',
          seq: 9,
          status: 'PENDING',
          tasks: [
            taskFixture({
              id: 'shared-1',
              orderId: 'order-1',
              type: 'DELIVERY',
              status: 'PENDING',
            }),
            taskFixture({
              id: 'shared-2',
              orderId: 'order-2',
              type: 'DELIVERY',
              status: 'PENDING',
            }),
          ],
        }),
      ],
    });
    await applyTripsPage(db, { trips: [trip], visibleTripIds: [trip.id], nextCursor: 'c2' });
  };
  const notReady = async (id: string) => {
    const pickup = taskFixture({
      id,
      orderId: 'order-1',
      type: 'PICKUP',
      status: 'PENDING',
      requiredPhotos: 1,
      signatureRequired: true,
      documentPhotoRequired: true,
      recipientNameRequired: true,
    });
    await reportTaskIssue(
      db,
      { tripId: 'trip-1', stopId: `stop-${id}`, task: pickup },
      { ...issue, eventId: `ev-${id}`, issueType: 'NOT_READY', items: [], photos: [photo(id)] },
      null,
    );
  };
  const taskStatus = async (id: string) => (await db.tasks.get(id))?.status;

  it('DEC08_hangChuaSanSang_layThatBai_anViecGiaoCuaDungDonDo_khongDoiChuKy', async () => {
    await givenPickups('p1');

    await notReady('p1');

    expect(await taskStatus('p1')).toBe('FAILED');
    expect((await db.stops.get('stop-p1'))?.status).toBe('FAILED');
    expect(await taskStatus('own')).toBe('CANCELLED');
    expect((await db.stops.get('stop-own'))?.status).toBe('CANCELLED');
    expect(await taskStatus('shared-1')).toBe('CANCELLED');
    expect(await taskStatus('shared-2')).toBe('PENDING');
    expect((await db.stops.get('stop-shared'))?.status).toBe('PENDING');
  });

  it('DEC08_conDiemLayKhac_giuViecGiao_choDenKhiDiemLayCuoiCungThatBai', async () => {
    await givenPickups('p1', 'p2');

    await notReady('p1');
    expect(await taskStatus('own')).toBe('PENDING');

    await notReady('p2');
    expect(await taskStatus('own')).toBe('CANCELLED');
  });

  it('BR14_ketThucChuyen_canKmVaAnh_hoacBaoDongHoHong', async () => {
    await expect(
      completeTrip(db, 'trip-1', { eventId: 'ev-1', odometerKm: 100, photo: null }, null),
    ).rejects.toThrow('ODOMETER_REQUIRED');

    await completeTrip(db, 'trip-1', { eventId: 'ev-2', odometerKm: null, photo: null }, null);

    const [ev] = await db.outbox.toArray();
    expect(ev?.payload).toEqual({ odometerBroken: true });
    expect((await db.trips.get('trip-1'))?.status).toBe('COMPLETED');
  });

  it('DRV08_suCoVaSos_vaoHangChoKhiMatSong', async () => {
    await reportIncident(
      db,
      { eventId: 'ev-1', incidentType: 'BREAKDOWN', note: 'Nổ lốp', photos: [photo('p1')] },
      null,
    );
    await raiseSos(db, null);

    const events = await db.outbox.toArray();
    expect(events.map((e) => e.type).sort()).toEqual(['INCIDENT_REPORTED', 'SOS_RAISED']);
    expect(events.every((e) => e.status === 'PENDING' && e.tripId === null)).toBe(true);
    expect(await db.blobs.count()).toBe(1);
  });
});
