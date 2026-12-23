import 'fake-indexeddb/auto';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { TRIP_STATUS } from '@tms/domain';
import { afterEach, beforeEach, describe, expect, it, vi as vitest } from 'vitest';
import { type DriverTrip } from '../api/driverApi.js';
import { TmsDriverDb } from '../db/driverDb.js';
import { claimLocalTrips, forgetSession } from '../session/sessionCache.js';
import { tripFixture } from '../trips/fixtures.js';
import { applyTripsPage } from '../trips/tripStore.js';
import { vi } from '../vi.js';
import { SyncStatusBar } from './SyncStatusBar.js';
import { TripDetailScreen } from './TripDetailScreen.js';

const sync = { isOnline: false, pendingCount: 0, pendingOverdue: false, warnMinutes: 30 };
const reasons = [
  { code: 'SICK', label: 'Ốm', requiresNote: false },
  { code: 'OTHER', label: 'Khác', requiresNote: true },
];

describe('Nhận, từ chối, thay đổi từ điều phối (P09-T05b, DRV-02, BR-29)', () => {
  let db: TmsDriverDb;

  beforeEach(async () => {
    db = new TmsDriverDb(`tms-driver-actions-${String(Math.random())}`);
    await claimLocalTrips(db, 'driver-1');
  });

  afterEach(async () => {
    cleanup();
    await db.delete();
  });

  async function receive(trip: DriverTrip = tripFixture()) {
    await applyTripsPage(db, { trips: [trip], visibleTripIds: [trip.id], nextCursor: 'c' });
  }

  function open(onRejected?: () => void) {
    render(
      <TripDetailScreen
        db={db}
        tripId="trip-1"
        onBack={vitest.fn()}
        sync={sync}
        rejectReasons={reasons}
        captureLocation={() => Promise.resolve(null)}
        onQueued={vitest.fn()}
        onRejected={onRejected}
      />,
    );
  }

  async function queued(type: string) {
    return (await db.outbox.toArray()).filter((e) => e.type === type);
  }

  async function clickButton(name: string) {
    fireEvent.click(await screen.findByRole('button', { name }));
  }

  it('Thanh đồng bộ không báo "đã đồng bộ tất cả" khi còn mục máy chủ không nhận (EP-003-T02)', () => {
    render(<SyncStatusBar {...sync} isOnline quarantinedCount={2} />);
    expect(screen.queryByText(vi.home.allSynced)).toBeNull();
    expect(screen.getByRole('alert').textContent).toContain(vi.home.quarantined(2));
  });

  it('BR29_mở chuyến được giao thì ghi TRIP_SEEN, không xếp trùng khi còn chờ gửi', async () => {
    await receive();
    open();
    await waitFor(async () => {
      expect(await queued('TRIP_SEEN')).toHaveLength(1);
    });
    cleanup();
    open();
    await screen.findByRole('button', { name: vi.actions.accept });
    expect(await queued('TRIP_SEEN')).toHaveLength(1);

    // Đã gửi xong, rồi chuyến bị thu hồi và gửi lại mà máy không hay: mở lại vẫn báo đã xem
    cleanup();
    await db.outbox.clear();
    await receive();
    open();
    await waitFor(async () => {
      expect(await queued('TRIP_SEEN')).toHaveLength(1);
    });
  });

  it('thay đổi chưa bấm "Đã xem" vẫn còn sau khi hết phiên rồi đăng nhập lại', async () => {
    await claimLocalTrips(db, 'driver-1');
    await receive(tripFixture({ status: 'ACCEPTED' }));
    await receive(tripFixture({ status: 'ACCEPTED', waybillVersion: 2 }));

    await forgetSession(db);
    await claimLocalTrips(db, 'driver-1');
    await receive(tripFixture({ status: 'ACCEPTED', waybillVersion: 2 }));
    open();

    expect(await screen.findByText(vi.actions.changed)).toBeInTheDocument();
  });

  it('nhận chuyến khi mất sóng: xếp hàng chờ và trạng thái đổi ngay trên máy', async () => {
    await receive();
    open();
    await clickButton(vi.actions.accept);

    await screen.findByText(TRIP_STATUS.ACCEPTED.label);
    expect(await queued('TRIP_ACCEPTED')).toHaveLength(1);

    // Trang chuyến cũ của máy chủ không được đè lên thao tác chưa gửi
    await receive();
    expect((await db.trips.get('trip-1'))?.status).toBe('ACCEPTED');
  });

  it('BR29_từ chối bắt buộc chọn lý do, lý do "khác" bắt buộc ghi chú', async () => {
    await receive();
    open();
    await clickButton(vi.actions.reject);

    const confirm = await screen.findByRole('button', { name: vi.actions.confirmReject });
    expect(confirm).toBeDisabled();
    fireEvent.change(screen.getByLabelText(vi.actions.reason), { target: { value: 'OTHER' } });
    expect(confirm).toBeDisabled();
    fireEvent.change(screen.getByLabelText(vi.actions.note), { target: { value: 'Xe hỏng' } });
    fireEvent.click(confirm);

    await screen.findByText(vi.actions.rejected);
    expect((await queued('TRIP_REJECTED'))[0]?.payload).toEqual({
      reasonCode: 'OTHER',
      note: 'Xe hỏng',
    });
    expect((await db.trips.get('trip-1'))?.rejected).toBe(true);
  });

  it('gửi từ chối xong thì báo để rời trang chi tiết', async () => {
    await receive();
    const onRejected = vitest.fn();
    open(onRejected);
    await clickButton(vi.actions.reject);
    fireEvent.change(await screen.findByLabelText(vi.actions.reason), {
      target: { value: 'SICK' },
    });
    await clickButton(vi.actions.confirmReject);

    await waitFor(() => {
      expect(onRejected).toHaveBeenCalledOnce();
    });
  });

  it('waybillVersion tăng thì báo thay đổi, bấm "Đã xem" gửi CHANGE_ACKNOWLEDGED', async () => {
    await receive(tripFixture({ status: 'ACCEPTED' }));
    await receive(tripFixture({ status: 'ACCEPTED', waybillVersion: 2 }));
    open();
    await clickButton(vi.actions.acknowledge);

    await waitFor(() => {
      expect(screen.queryByText(vi.actions.changed)).not.toBeInTheDocument();
    });
    expect((await queued('CHANGE_ACKNOWLEDGED'))[0]?.payload).toEqual({ tripVersion: 2 });
  });

  it('sự kiện bị CONFLICT thì hiện "Điều phối sẽ kiểm tra"', () => {
    const dismiss = vitest.fn();
    render(<SyncStatusBar {...sync} conflict onDismissConflict={dismiss} />);

    expect(screen.getByText(vi.actions.conflict)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: vi.actions.dismiss }));
    expect(dismiss).toHaveBeenCalled();
  });
});
