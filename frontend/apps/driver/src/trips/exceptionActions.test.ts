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
