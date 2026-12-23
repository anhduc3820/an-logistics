import 'fake-indexeddb/auto';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi as vitest } from 'vitest';
import { type LocalBlob, recordDriverAction, TmsDriverDb } from '../db/driverDb.js';
import { COMPANY_ID_KEY } from '../session/resolveSession.js';
import { tripFixture } from '../trips/fixtures.js';
import { applyTripsPage } from '../trips/tripStore.js';
import { vi } from '../vi.js';
import { LostPhotos } from './LostPhotos.js';
import { SyncStatusBar } from './SyncStatusBar.js';
import { claimLocalTrips } from '../session/sessionCache.js';

vitest.mock('../media/PhotoField.js', () => ({
  PhotoField: ({
    label,
    onCaptured,
  }: {
    label: string;
    onCaptured: (b: Blob, f: boolean) => void;
  }) => (
    <button
      type="button"
      onClick={() => {
        onCaptured(new Blob(['jpeg']), false);
      }}
    >
      {label}
    </button>
  ),
}));
vitest.mock('../media/photoCapture.js', async (original) => ({
  ...(await original<typeof import('../media/photoCapture.js')>()),
  buildLocalBlob: (input: { eventId: string }) =>
    Promise.resolve({ ...lostBlob(input.eventId, 'new'), status: 'PENDING' }),
}));

function lostBlob(eventId: string, key: string): LocalBlob {
  return {
    blobId: key,
    eventId,
    mimeType: 'image/jpeg',
    data: new Blob(['x']),
    status: 'FAILED',
    s3Key: key,
    createdAt: 1,
  };
}

describe('Chụp lại ảnh không gửi được (EP-003-T04)', () => {
  let db: TmsDriverDb;
  const onQueued = vitest.fn();

  beforeEach(async () => {
    db = new TmsDriverDb(`tms-lost-ui-${String(Math.random())}`);
    await claimLocalTrips(db, 'driver-1');
    onQueued.mockClear();
    await db.meta.put({ key: COMPANY_ID_KEY, value: 'c-1' });
    await applyTripsPage(db, {
      trips: [tripFixture({ status: 'IN_PROGRESS' })],
      visibleTripIds: ['trip-1'],
      nextCursor: 'c',
    });
  });
  afterEach(async () => {
    cleanup();
    await db.delete();
  });

  async function lose(eventId: string, type: string, stopId: string | null, tripId = 'trip-1') {
    const payload =
      type === 'TRIP_STARTED' ? { odometerPhotoKey: eventId } : { photoKeys: [eventId] };
    await recordDriverAction(db, {
      eventId,
      type,
      tripId,
      stopId,
      payload,
      blobs: [lostBlob(eventId, eventId)],
    });
    await db.outbox.update(eventId, { status: 'QUARANTINED', lastError: 'PHOTO_FORBIDDEN' });
  }
  const open = (tripId?: string) =>
    render(
      <LostPhotos
        db={db}
        tripId={tripId}
        captureLocation={() => Promise.resolve(null)}
        onQueued={onQueued}
      />,
    );

  it('nêu rõ điểm thiếu ảnh; chụp lại thì sự kiện chờ gửi lại', async () => {
    await lose('ev-1', 'TASK_COMPLETED', 'stop-1');
    open('trip-1');
    fireEvent.click(await screen.findByRole('button', { name: /12 Đường Thử/ }));
    await waitFor(() => {
      expect(onQueued).toHaveBeenCalledOnce();
    });
    expect(await db.outbox.get('ev-1')).toMatchObject({
      status: 'PENDING',
      payload: { photoKeys: ['new'] },
    });
    await waitFor(() => {
      expect(screen.queryByRole('alert')).toBeNull();
    });
  });

  it('ảnh của chuyến khác chỉ hiện ở trang chủ, ảnh bắt đầu chuyến hiện ở mọi nơi', async () => {
    await lose('ev-1', 'TASK_COMPLETED', 'stop-1');
    await lose('ev-2', 'TRIP_STARTED', null);
    open('trip-khac');
    expect(await screen.findAllByRole('button')).toHaveLength(1);
    expect(screen.getByRole('button', { name: new RegExp(vi.start.odometerPhoto) })).toBeTruthy();
    cleanup();
    open();
    await waitFor(() => {
      expect(screen.getAllByRole('button')).toHaveLength(2);
    });
  });

  it('thanh đồng bộ báo số ảnh cần chụp lại', () => {
    render(
      <SyncStatusBar
        isOnline
        pendingCount={0}
        pendingOverdue={false}
        warnMinutes={30}
        lostPhotoCount={2}
      />,
    );
    expect(screen.getByRole('alert').textContent).toContain(vi.lostPhotos.count(2));
    expect(screen.queryByText(vi.home.allSynced)).toBeNull();
  });
});
