import 'fake-indexeddb/auto';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi as vitest } from 'vitest';
import { vi } from '../vi.js';
import { DriverHomeScreen } from './DriverHomeScreen.js';

describe('Đăng xuất khi còn dữ liệu trên máy (tab 5)', () => {
  afterEach(cleanup);

  it('chỉ còn sự kiện bị từ chối thì giải thích vì sao chưa đăng xuất được', () => {
    const onLogout = vitest.fn();
    render(
      <DriverHomeScreen
        driverName="Tài xế Thử"
        bootstrap={{
          openShift: null,
          settings: {
            syncPendingWarnMin: 30,
            driverMinAppVersion: '1.0.0',
            sosHotline: '',
            driverHistoryDays: 7,
            shiftAutoCloseIdleH: 2,
          },
          reasonCodes: [],
          consent: { active: false, policyVersion: null, grantedAt: null, withdrawnAt: null },
          serverTime: '2026-12-08T00:00:00Z',
        }}
        isOnline
        pendingCount={0}
        rejectedCount={1}
        pendingOverdue={false}
        isSyncing={false}
        swUpdate={null}
        onSyncNow={vitest.fn()}
        onEndShift={vitest.fn()}
        onConsentChanged={vitest.fn()}
        onLogout={onLogout}
        onOpenTrip={vitest.fn()}
        conflict={false}
        onDismissConflict={vitest.fn()}
        captureLocation={() => Promise.resolve(null)}
        onQueued={vitest.fn()}
      />,
    );

    fireEvent.click(screen.getByRole('button', { name: vi.nav.shift }));
    fireEvent.click(screen.getByRole('button', { name: vi.home.logout }));

    expect(screen.getByText(vi.home.logoutBlockedRejected)).toBeInTheDocument();
    expect(onLogout).not.toHaveBeenCalled();
  });

  it('nút bật thông báo dùng khoá máy chủ trả trong bootstrap', () => {
    vitest.stubGlobal('Notification', { permission: 'default', requestPermission: vitest.fn() });
    const props = {
      driverName: 'Tài xế Thử',
      isOnline: true,
      pendingCount: 0,
      rejectedCount: 0,
      pendingOverdue: false,
      isSyncing: false,
      swUpdate: null,
      onSyncNow: vitest.fn(),
      onEndShift: vitest.fn(),
      onConsentChanged: vitest.fn(),
      onLogout: vitest.fn(),
      onOpenTrip: vitest.fn(),
      conflict: false,
      onDismissConflict: vitest.fn(),
      captureLocation: () => Promise.resolve(null),
      onQueued: vitest.fn(),
    };
    const bootstrap = {
      openShift: null,
      settings: {
        syncPendingWarnMin: 30,
        driverMinAppVersion: '1.0.0',
        sosHotline: '',
        driverHistoryDays: 7,
        shiftAutoCloseIdleH: 2,
      },
      reasonCodes: [],
      consent: { active: false, policyVersion: null, grantedAt: null, withdrawnAt: null },
      serverTime: '2026-12-08T00:00:00Z',
    };
    const { rerender } = render(
      <DriverHomeScreen {...props} bootstrap={{ ...bootstrap, vapidPublicKey: 'BKey' }} />,
    );
    expect(screen.getByRole('button', { name: vi.push.enable })).toBeInTheDocument();

    rerender(<DriverHomeScreen {...props} bootstrap={{ ...bootstrap, vapidPublicKey: null }} />);
    expect(screen.queryByRole('button', { name: vi.push.enable })).not.toBeInTheDocument();
    vitest.unstubAllGlobals();
  });
});
