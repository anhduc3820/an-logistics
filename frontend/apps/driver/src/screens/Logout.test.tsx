import 'fake-indexeddb/auto';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi as vitest } from 'vitest';
import { vi } from '../vi.js';
import { DriverHomeScreen, type DriverHomeScreenProps } from './DriverHomeScreen.js';

describe('Đăng xuất khi còn dữ liệu trên máy (tab 5)', () => {
  afterEach(cleanup);

  const show = (onLogout: ReturnType<typeof vitest.fn>, pendingCount = 0) => {
    render(
      <DriverHomeScreen
        driverName="Tài xế Thử"
        bootstrap={{
          openShift: null,
          settings: {
            syncPendingWarnMin: 30,
            driverMinAppVersion: '1.0.0',
            sosHotline: '19001000',
            driverHistoryDays: 7,
            shiftAutoCloseIdleH: 2,
          },
          reasonCodes: [],
          consent: { active: false, policyVersion: null, grantedAt: null, withdrawnAt: null },
          serverTime: '2026-12-08T00:00:00Z',
        }}
        isOnline
        pendingCount={pendingCount}
        rejectedCount={1}
        pendingOverdue={false}
        isSyncing={false}
        swUpdate={null}
        onSyncNow={vitest.fn()}
        onEndShift={vitest.fn()}
        onConsentChanged={vitest.fn()}
        onLogout={onLogout as DriverHomeScreenProps['onLogout']}
        onOpenTrip={vitest.fn()}
        conflict={false}
        onDismissConflict={vitest.fn()}
        captureLocation={() => Promise.resolve(null)}
        onQueued={vitest.fn()}
      />,
    );
    fireEvent.click(screen.getByRole('button', { name: vi.nav.shift }));
    fireEvent.click(screen.getByRole('button', { name: vi.home.logout }));
  };

  it.each([
    ['WAITING', vi.home.logoutBlockedPending],
    ['BLOCKED', vi.home.logoutBlockedRejected],
  ])('%s: ở lại và giải thích vì sao chưa đăng xuất được', async (state, text) => {
    const onLogout = vitest.fn().mockResolvedValue({ state });
    show(onLogout, 2);
    expect(await screen.findByText(text)).toBeInTheDocument();
    expect(onLogout).toHaveBeenCalledExactlyOnceWith({ giveUpPhotos: false, left: 0 });
  });

  it('còn ảnh không gửi được: phải đồng ý bỏ ảnh; quay lại thì không có gì xảy ra', async () => {
    const onLogout = vitest.fn().mockResolvedValue({ state: 'PHOTOS', count: 2 });
    show(onLogout);
    expect(await screen.findByText(vi.home.logoutPhotos(2))).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: vi.home.logoutBack }));
    expect(screen.queryByText(vi.home.logoutPhotos(2))).not.toBeInTheDocument();
    expect(onLogout).toHaveBeenCalledTimes(1);

    fireEvent.click(screen.getByRole('button', { name: vi.home.logout }));
    fireEvent.click(await screen.findByRole('button', { name: vi.home.logoutDropPhotos }));
    expect(onLogout).toHaveBeenLastCalledWith({ giveUpPhotos: true, left: 0 });
  });

  it('TC-103-U12 việc nằm lại trên máy: báo số lượng, có SOS thì hiện số trực', async () => {
    const onLogout = vitest.fn().mockResolvedValue({ state: 'READY', left: 3, sos: true });
    show(onLogout);
    expect(await screen.findByText(vi.home.logoutLeft(3))).toBeInTheDocument();
    expect(screen.getByRole('link', { name: vi.emergency.call })).toHaveAttribute(
      'href',
      'tel:19001000',
    );
    fireEvent.click(screen.getByRole('button', { name: vi.home.logoutAnyway }));
    expect(onLogout).toHaveBeenLastCalledWith({ giveUpPhotos: false, left: 3 });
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
