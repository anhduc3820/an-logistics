import 'fake-indexeddb/auto';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi as vitest } from 'vitest';
import { driverDb, type LocalTrip } from '../db/driverDb.js';
import { vi } from '../vi.js';
import { DriverHomeScreen } from './DriverHomeScreen.js';

function renderHome(onEndShift: () => Promise<boolean>) {
  render(
    <DriverHomeScreen
      driverName="Tài xế Thử"
      bootstrap={{
        openShift: {
          id: 's1',
          startedAt: '2026-12-16T01:00:00Z',
          lastActivityAt: '2026-12-16T01:00:00Z',
        },
        settings: {
          syncPendingWarnMin: 30,
          driverMinAppVersion: '1.0.0',
          sosHotline: '',
          driverHistoryDays: 7,
          shiftAutoCloseIdleH: 2,
        },
        reasonCodes: [],
        consent: { active: false, policyVersion: null, grantedAt: null, withdrawnAt: null },
        serverTime: '2026-12-16T01:00:00Z',
      }}
      isOnline
      pendingCount={0}
      rejectedCount={0}
      pendingOverdue={false}
      isSyncing={false}
      swUpdate={null}
      onSyncNow={vitest.fn()}
      onEndShift={onEndShift}
      onConsentChanged={vitest.fn()}
      onLogout={vitest.fn()}
      onOpenTrip={vitest.fn()}
      conflict={false}
      onDismissConflict={vitest.fn()}
      captureLocation={() => Promise.resolve(null)}
      onQueued={vitest.fn()}
      tab="shift"
    />,
  );
}

const runningTrip = {
  id: 't1',
  status: 'IN_PROGRESS',
  updatedAt: '2026-12-16T01:00:00Z',
  data: { id: 't1', code: 'CX-1', waybillVersion: 0 },
  ackedWaybillVersion: 0,
  rejected: false,
} as unknown as LocalTrip;

const endButton = () => screen.getByRole('button', { name: vi.home.endShift });

describe('Kết thúc ca (BR-27, DRV-01)', () => {
  afterEach(async () => {
    cleanup();
    await driverDb.trips.clear();
  });

  it('BR27_còn chuyến đang chạy thì không cho kết ca và nói rõ lý do', async () => {
    await driverDb.trips.put(runningTrip);
    const onEndShift = vitest.fn().mockResolvedValue(true);
    renderHome(onEndShift);

    expect(await screen.findByText(vi.home.endShiftBlockedTrip)).toBeInTheDocument();
    expect(endButton()).toBeDisabled();
    fireEvent.click(endButton());
    expect(onEndShift).not.toHaveBeenCalled();
  });

  it('BR27_không còn chuyến thì kết ca và báo đã ghi nhận', async () => {
    const onEndShift = vitest.fn().mockResolvedValue(true);
    renderHome(onEndShift);

    fireEvent.click(endButton());

    expect(await screen.findByText(vi.home.endShiftConfirm)).toBeInTheDocument();
  });

  it('máy chủ từ chối thì không báo thành công', async () => {
    renderHome(vitest.fn().mockResolvedValue(false));

    fireEvent.click(endButton());

    expect(await screen.findByText(vi.home.endShiftRejected)).toBeInTheDocument();
    await waitFor(() => {
      expect(screen.queryByText(vi.home.endShiftConfirm)).toBeNull();
    });
  });
});
