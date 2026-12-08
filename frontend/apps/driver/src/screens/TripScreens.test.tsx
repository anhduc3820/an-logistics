import 'fake-indexeddb/auto';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { TRIP_STATUS } from '@tms/domain';
import { afterEach, beforeEach, describe, expect, it, vi as vitest } from 'vitest';
import { TmsDriverDb } from '../db/driverDb.js';
import { tripFixture } from '../trips/fixtures.js';
import { applyTripsPage } from '../trips/tripStore.js';
import { vi } from '../vi.js';
import { TripDetailScreen } from './TripDetailScreen.js';
import { TripList } from './TripList.js';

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
});
