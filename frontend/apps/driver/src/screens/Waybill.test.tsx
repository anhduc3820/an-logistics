import 'fake-indexeddb/auto';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi as vitest } from 'vitest';
import { TmsDriverDb } from '../db/driverDb.js';
import { tripFixture } from '../trips/fixtures.js';
import { applyTripsPage } from '../trips/tripStore.js';
import { vi } from '../vi.js';
import { TripDetailScreen } from './TripDetailScreen.js';

const props = {
  sync: { isOnline: false, pendingCount: 0, pendingOverdue: false, warnMinutes: 30 },
  rejectReasons: [],
  captureLocation: () => Promise.resolve(null),
  onQueued: () => undefined,
};

describe('Giấy vận tải (P09-T05c, DRV-02, Đ-18)', () => {
  let db: TmsDriverDb;

  beforeEach(() => {
    db = new TmsDriverDb(`tms-driver-waybill-${String(Math.random())}`);
  });

  afterEach(async () => {
    cleanup();
    await db.delete();
  });

  async function openTrip(status: string) {
    await applyTripsPage(db, {
      trips: [tripFixture({ status })],
      visibleTripIds: ['trip-1'],
      nextCursor: 'c',
    });
    render(<TripDetailScreen db={db} tripId="trip-1" onBack={vitest.fn()} {...props} />);
    await screen.findByText(/12 Đường Thử/);
  }

  it('chưa nhận chuyến thì chưa có giấy vận tải', async () => {
    await openTrip('DISPATCHED');

    expect(screen.queryByRole('button', { name: vi.waybill.open })).not.toBeInTheDocument();
  });

  it('đã nhận chuyến thì mở được khi mất sóng, dựng từ dữ liệu trên máy', async () => {
    const fetchSpy = vitest.spyOn(globalThis, 'fetch');
    await openTrip('ACCEPTED');

    fireEvent.click(screen.getByRole('button', { name: vi.waybill.open }));

    expect(screen.getByText(vi.waybill.version(1))).toBeInTheDocument();
    expect(screen.getByText('Công ty Thử Nghiệm')).toBeInTheDocument();
    expect(screen.getByText('Khách Mẫu')).toBeInTheDocument();
    expect(fetchSpy).not.toHaveBeenCalled();
  });
});
