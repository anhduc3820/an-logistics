import 'fake-indexeddb/auto';
import {
  cleanup,
  configure,
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi as vitest } from 'vitest';
import { type DriverTrip } from '../api/driverApi.js';
import { TmsDriverDb } from '../db/driverDb.js';
import { stopFixture, taskFixture, tripFixture } from '../trips/fixtures.js';
import { applyTripsPage } from '../trips/tripStore.js';
import { vi } from '../vi.js';
import { TripDetailScreen } from './TripDetailScreen.js';
import { claimLocalTrips } from '../session/sessionCache.js';

// Camera và ô ký không chạy trong jsdom: thay bằng nút giả trả về một ảnh/chữ ký.
vitest.mock('../media/PhotoField.js', () => ({
  PhotoField: ({
    label,
    onCaptured,
  }: {
    label: string;
    onCaptured: (b: Blob, fb: boolean) => void;
  }) => (
    <button
      type="button"
      onClick={() => {
        onCaptured(new Blob(['jpeg'], { type: 'image/jpeg' }), false);
      }}
    >
      {`chụp:${label}`}
    </button>
  ),
}));
vitest.mock('../media/SignatureCanvas.js', () => ({
  SignatureCanvas: ({ onChange }: { onChange: (b: Blob | null) => void }) => (
    <button
      type="button"
      onClick={() => {
        onChange(new Blob(['png'], { type: 'image/png' }));
      }}
    >
      ký
    </button>
  ),
}));

// Các test này dựng cả màn hình và tính tên truy cập của nhiều nút: chạy song song với cả bộ test thì chậm
configure({ asyncUtilTimeout: 5000 });
vitest.setConfig({ testTimeout: 20_000 });

const COMPANY = '0193a6d1-7c2e-7b10-9f3e-2b8c1d4e5f60';
const sync = { isOnline: false, pendingCount: 0, pendingOverdue: false, warnMinutes: 30 };
const skipReasons = [{ code: 'GATE_CLOSED', label: 'Cổng đóng', requiresNote: false }];

describe('Màn hình tại điểm (P11-T05, DRV-03/04/05; BR-10…BR-14)', () => {
  let db: TmsDriverDb;

  beforeEach(async () => {
    db = new TmsDriverDb(`tms-stops-${String(Math.random())}`);
    await claimLocalTrips(db, 'driver-1');
    await db.meta.put({ key: 'companyId', value: COMPANY });
  });
  afterEach(async () => {
    cleanup();
    await db.delete();
  });

  async function receive(trip: DriverTrip) {
    await applyTripsPage(db, { trips: [trip], visibleTripIds: [trip.id], nextCursor: 'c' });
  }

  function open() {
    render(
      <TripDetailScreen
        db={db}
        tripId="trip-1"
        onBack={vitest.fn()}
        sync={sync}
        rejectReasons={[]}
        skipReasons={skipReasons}
        captureLocation={() => Promise.resolve({ lat: 10.9, lon: 106.7 })}
        onQueued={vitest.fn()}
      />,
    );
  }

  const button = (name: string | RegExp) => screen.findByRole('button', { name });
  const types = async () => (await db.outbox.toArray()).map((e) => e.type);

  const twoStops = () =>
    tripFixture({
      status: 'ACCEPTED',
      stops: [
        stopFixture({ id: 'stop-1', seq: 1, tasks: [taskFixture({ id: 'task-1' })] }),
        stopFixture({
          id: 'stop-2',
          seq: 2,
          addressText: 'Kho B',
          tasks: [
            taskFixture({
              id: 'task-2',
              requiredPhotos: 0,
              signatureRequired: false,
              recipientNameRequired: false,
            }),
          ],
        }),
      ],
    });

  it('BR14_startRequiresOdometerAndPhoto: không có km hoặc ảnh thì không bắt đầu được', async () => {
    await receive(twoStops());
    open();
    fireEvent.click(await button(vi.start.open));
    const submit = await button(vi.start.submit);
    expect(submit).toBeDisabled();

    fireEvent.change(screen.getByLabelText(vi.start.odometer), { target: { value: '12345,5' } });
    expect(submit).toBeDisabled();

    fireEvent.click(await button(new RegExp(vi.start.odometerPhoto)));
    await waitFor(
      () => {
        expect(submit).toBeEnabled();
      },
      { timeout: 4000 },
    );
    // Chụp xong chưa được tự gửi: tài xế xem lại rồi mới bấm "Bắt đầu đi"
    expect(await types()).toEqual([]);
    fireEvent.click(submit);

    await waitFor(async () => {
      expect(await types()).toEqual(['TRIP_STARTED']);
    });
    const [event] = await db.outbox.toArray();
    expect(event?.payload['odometerKm']).toBe(12345.5);
    expect(event?.payload['odometerPhotoKey']).toMatch(new RegExp(`^proofs/${COMPANY}/`));
    expect(
      await db.blobs
        .where('eventId')
        .equals(event?.eventId ?? '')
        .count(),
    ).toBe(1);
    expect((await db.trips.get('trip-1'))?.status).toBe('IN_PROGRESS');
    expect((await db.stops.get('stop-1'))?.status).toBe('EN_ROUTE');
  });

  it('BR11_nút lớn đi đúng thứ tự đến → bắt đầu làm → hoàn thành → rời điểm', async () => {
    await receive(twoStops());
    open();
    fireEvent.click(await button(vi.start.open));
    fireEvent.change(screen.getByLabelText(vi.start.odometer), { target: { value: '100' } });
    fireEvent.click(await button(new RegExp(vi.start.odometerPhoto)));
    const start = await button(vi.start.submit);
    await waitFor(
      () => {
        expect(start).toBeEnabled();
      },
      { timeout: 4000 },
    );
    fireEvent.click(start);

    fireEvent.click(await button(vi.stops.step.ARRIVE));
    fireEvent.click(await button(vi.stops.step.START_WORK));
    fireEvent.click(await button(vi.stops.step.COMPLETE));
    expect(await button(vi.proof.submit)).toBeDisabled();
  });

  it('BR12_blocksUntilAllProofsPresent: thiếu ảnh, chữ ký, tên người nhận thì không hoàn thành', async () => {
    await receive(
      tripFixture({
        status: 'IN_PROGRESS',
        stops: [stopFixture({ status: 'IN_SERVICE' })],
      }),
    );
    open();
    fireEvent.click(await button(vi.stops.step.COMPLETE));
    const submit = await button(vi.proof.submit);
    expect(submit).toBeDisabled();
    expect(screen.getByText(vi.proof.missing.PHOTOS)).toBeInTheDocument();
    expect(screen.getByText(vi.proof.missing.SIGNATURE)).toBeInTheDocument();
    expect(screen.getByText(vi.proof.missing.RECIPIENT_NAME)).toBeInTheDocument();

    const photoButton = await button(new RegExp(`chụp:${vi.proof.photos(0, 2)}`));
    fireEvent.click(photoButton);
    await waitFor(() => {
      expect(screen.getAllByText(vi.proof.photos(1, 2), { exact: false }).length).toBeGreaterThan(
        0,
      );
    });
    fireEvent.click(await button(new RegExp('chụp:')));
    fireEvent.click(await button('ký'));
    fireEvent.change(screen.getByLabelText(vi.proof.recipient), {
      target: { value: 'Nguyễn Văn B' },
    });
    await waitFor(
      () => {
        expect(submit).toBeEnabled();
      },
      { timeout: 4000 },
    );
    fireEvent.click(submit);

    await waitFor(async () => {
      expect(await types()).toEqual(['TASK_COMPLETED']);
    });
    const [event] = await db.outbox.toArray();
    expect(event?.stopTaskId).toBe('task-1');
    expect(event?.payload['recipientName']).toBe('Nguyễn Văn B');
    expect(event?.payload['photoKeys']).toHaveLength(2);
    expect(event?.payload['signatureKey']).toMatch(/\.png$/);
    expect(await db.blobs.count()).toBe(3);
    expect((await db.tasks.get('task-1'))?.status).toBe('DONE');
    expect((await db.stops.get('stop-1'))?.status).toBe('DONE');
    // Xong việc thì nút lớn chuyển sang "Rời điểm"
    expect(await button(vi.stops.step.DEPART)).toBeInTheDocument();
  });

  it('BR11_bỏ qua điểm kèm lý do nhóm SKIP, điểm kế tiếp thành EN_ROUTE', async () => {
    await receive({ ...twoStops(), status: 'IN_PROGRESS' });
    await db.stops.update('stop-1', { status: 'EN_ROUTE' });
    open();
    fireEvent.click(await button(vi.stops.skip));
    const confirm = await button(vi.stops.confirmSkip);
    expect(confirm).toBeDisabled();
    fireEvent.change(screen.getByLabelText(vi.stops.skipReason), {
      target: { value: 'GATE_CLOSED' },
    });
    fireEvent.click(confirm);

    await waitFor(async () => {
      expect(await types()).toEqual(['STOP_SKIPPED']);
    });
    expect((await db.outbox.toArray())[0]?.payload).toEqual({ reasonCode: 'GATE_CLOSED' });
    expect((await db.stops.get('stop-1'))?.status).toBe('SKIPPED');
    expect((await db.stops.get('stop-2'))?.status).toBe('EN_ROUTE');
  });

  /** Điểm đầu đã làm xong và đã rời; điểm sau ở trạng thái cho trước. */
  const finishedTrip = (last: string): DriverTrip => {
    const departedAt = '2026-12-09T02:00:00Z';
    return tripFixture({
      status: 'IN_PROGRESS',
      stops: [
        stopFixture({ id: 'stop-1', seq: 1, status: 'DONE', departedAt }),
        stopFixture({
          id: 'stop-2',
          seq: 2,
          addressText: 'Kho B',
          status: last,
          departedAt: last === 'DONE' ? departedAt : null,
          tasks: [taskFixture({ id: 'task-2' })],
        }),
      ],
    });
  };

  it('DEC02_kết thúc khi còn điểm bỏ qua: thấy tên điểm, quay lại được, hoặc vẫn kết thúc với đúng một sự kiện', async () => {
    await receive(finishedTrip('SKIPPED'));
    open();

    fireEvent.click(await button(vi.finish.open));
    expect(
      await screen.findByRole('heading', { name: vi.finish.skippedTitle }),
    ).toBeInTheDocument();
    expect(within(screen.getByLabelText(vi.finish.skippedTitle)).getByText('Kho B')).toBeVisible();
    expect(screen.queryByRole('button', { name: vi.finish.submit })).not.toBeInTheDocument();

    fireEvent.click(await button(vi.finish.backToStop));
    expect(await button(vi.stops.step.ARRIVE)).toBeInTheDocument();
    expect(await types()).toEqual([]);

    fireEvent.click(await button(vi.finish.open));
    fireEvent.click(await button(vi.finish.leaveSkipped));
    fireEvent.click(await screen.findByLabelText(vi.finish.broken));
    fireEvent.click(await button(vi.finish.submit));
    await waitFor(async () => {
      expect(await types()).toEqual(['TRIP_COMPLETED']);
    });
  });

  it('DEC02_không còn điểm bỏ qua thì vào thẳng phần nhập km', async () => {
    await receive(finishedTrip('DONE'));
    open();

    fireEvent.click(await button(vi.finish.open));
    expect(await button(vi.finish.submit)).toBeInTheDocument();
    expect(screen.queryByText(vi.finish.skippedTitle)).not.toBeInTheDocument();
  });

  it('BR11_đổi thứ tự ghi actualSeq, giữ seq kế hoạch, bắt buộc lý do', async () => {
    await receive({ ...twoStops(), status: 'IN_PROGRESS' });
    await db.stops.update('stop-1', { status: 'EN_ROUTE' });
    open();
    fireEvent.click(await button(vi.stops.reorder));
    const save = await button(vi.stops.confirmReorder);
    expect(save).toBeDisabled();
    fireEvent.click(
      (await screen.findAllByRole('button', { name: vi.stops.moveDown }))[0] as HTMLElement,
    );
    fireEvent.change(screen.getByLabelText(vi.stops.reorderReason), {
      target: { value: 'GATE_CLOSED' },
    });
    fireEvent.click(save);

    await waitFor(async () => {
      expect(await types()).toEqual(['STOPS_REORDERED']);
    });
    expect((await db.outbox.toArray())[0]?.payload['stopIds']).toEqual(['stop-2', 'stop-1']);
    const [s1, s2] = [await db.stops.get('stop-1'), await db.stops.get('stop-2')];
    expect(s1?.seq).toBe(1);
    expect(s1?.data.actualSeq).toBe(2);
    expect(s2?.data.actualSeq).toBe(1);
  });

  it('DRV03_điểm có toạ độ có nút dẫn đường tới Google Maps, không có thì báo chưa có toạ độ', async () => {
    await receive(
      tripFixture({
        status: 'IN_PROGRESS',
        stops: [
          stopFixture({ id: 'stop-1', seq: 1, lat: 10.9, lng: 106.7 }),
          stopFixture({ id: 'stop-2', seq: 2, lat: null, lng: null, tasks: [] }),
        ],
      }),
    );
    open();
    const link = await screen.findByRole('link', { name: vi.stops.navigate });
    expect(link).toHaveAttribute(
      'href',
      'https://www.google.com/maps/dir/?api=1&destination=10.9,106.7&travelmode=driving',
    );
    expect(screen.getByText(vi.stops.noCoordinates)).toBeInTheDocument();
  });

  it('kéo chuyến từ máy chủ khi sự kiện còn chờ gửi không làm điểm lùi về trạng thái cũ', async () => {
    await receive({ ...twoStops(), status: 'IN_PROGRESS' });
    await db.stops.update('stop-1', { status: 'EN_ROUTE' });
    open();
    fireEvent.click(await button(vi.stops.step.ARRIVE));
    await waitFor(async () => {
      expect((await db.stops.get('stop-1'))?.status).toBe('ARRIVED');
    });
    // Máy chủ chưa nhận sự kiện: vẫn trả điểm ở trạng thái cũ
    await receive({ ...twoStops(), status: 'IN_PROGRESS' });
    expect((await db.stops.get('stop-1'))?.status).toBe('ARRIVED');
  });
});
