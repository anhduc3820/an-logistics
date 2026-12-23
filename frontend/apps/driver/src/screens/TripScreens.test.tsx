import 'fake-indexeddb/auto';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { TRIP_STATUS } from '@tms/domain';
import { afterEach, beforeEach, describe, expect, it, vi as vitest } from 'vitest';
import { TmsDriverDb } from '../db/driverDb.js';
import { stopFixture, tripFixture } from '../trips/fixtures.js';
import { applyTripsPage } from '../trips/tripStore.js';
import { vi } from '../vi.js';
import { TripDetailScreen } from './TripDetailScreen.js';
import { TripList } from './TripList.js';
import { claimLocalTrips } from '../session/sessionCache.js';

const sync = { isOnline: false, pendingCount: 2, pendingOverdue: false, warnMinutes: 30 };
const actions = {
  rejectReasons: [],
  captureLocation: () => Promise.resolve(null),
  onQueued: () => undefined,
};

describe('Danh sách và chi tiết chuyến (P09-T05a, DRV-02)', () => {
  let db: TmsDriverDb;

  beforeEach(async () => {
    db = new TmsDriverDb(`tms-driver-screens-${String(Math.random())}`);
    await claimLocalTrips(db, 'driver-1');
    const done = tripFixture({
      id: 'trip-2',
      code: 'CH-2612-0002',
      status: 'COMPLETED',
      stops: [],
    });
    await applyTripsPage(db, {
      trips: [tripFixture(), done],
      visibleTripIds: ['trip-1', 'trip-2'],
      nextCursor: 'c1',
    });
  });

  afterEach(async () => {
    cleanup();
    await db.delete();
  });

  it('tách chuyến đang làm và lịch sử, bấm vào chuyến thì mở', async () => {
    const onOpen = vitest.fn();
    render(<TripList db={db} onOpen={onOpen} />);

    await waitFor(() => {
      expect(screen.getByText('CH-2612-0001')).toBeInTheDocument();
    });
    expect(screen.getByText(vi.trips.history)).toBeInTheDocument();
    expect(screen.getByText(TRIP_STATUS.DISPATCHED.label)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /CH-2612-0001/ }));
    expect(onOpen).toHaveBeenCalledWith('trip-1');
  });

  it('chi tiết có điểm dừng, người liên hệ gọi được, hàng và yêu cầu bằng chứng', async () => {
    render(
      <TripDetailScreen db={db} tripId="trip-1" onBack={vitest.fn()} sync={sync} {...actions} />,
    );

    await waitFor(() => {
      expect(screen.getByText(/12 Đường Thử/)).toBeInTheDocument();
    });
    expect(screen.getByRole('link', { name: '+84900000001' })).toHaveAttribute(
      'href',
      'tel:+84900000001',
    );
    expect(screen.getByText(vi.home.pendingSync(2))).toBeInTheDocument();
    expect(screen.getByText(/Thùng carton/)).toBeInTheDocument();
    expect(screen.getByText(/1\.250,5 kg/)).toBeInTheDocument();
    expect(screen.getByText(new RegExp(vi.trips.proofPhotos(2)))).toBeInTheDocument();
  });

  it('chuyến đã bị gỡ khỏi máy thì báo không còn', async () => {
    render(
      <TripDetailScreen db={db} tripId="trip-9" onBack={vitest.fn()} sync={sync} {...actions} />,
    );

    await waitFor(() => {
      expect(screen.getByText(vi.trips.gone)).toBeInTheDocument();
    });
  });

  it('điểm đã huỷ của đơn bị gỡ thì không hiện và không tính vào tiến độ', async () => {
    const stops = [
      stopFixture(),
      stopFixture({ id: 'stop-2', seq: 2, addressText: 'Kho đã gỡ', status: 'CANCELLED' }),
    ];
    await applyTripsPage(db, {
      trips: [tripFixture({ waybillVersion: 2, stops })],
      visibleTripIds: ['trip-1'],
      nextCursor: 'c2',
    });
    render(<TripList db={db} onOpen={vitest.fn()} />);
    expect(await screen.findByLabelText(vi.trips.progress(0, 1))).toBeInTheDocument();
    cleanup();

    render(
      <TripDetailScreen db={db} tripId="trip-1" onBack={vitest.fn()} sync={sync} {...actions} />,
    );
    expect(await screen.findByText(vi.trips.progress(0, 1))).toBeInTheDocument();
    expect(screen.queryByText('Kho đã gỡ')).not.toBeInTheDocument();
  });
});
