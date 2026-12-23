import 'fake-indexeddb/auto';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { TmsDriverDb } from '../db/driverDb.js';
import { vi } from '../vi.js';
import { EmergencyBar, SOS_HOLD_MS } from './EmergencyBar.js';
import { raiseSos } from '../trips/exceptionActions.js';
import { claimLocalTrips } from '../session/sessionCache.js';

describe('Nút SOS (DRV-08, Đ-19)', () => {
  let db: TmsDriverDb;

  beforeEach(async () => {
    db = new TmsDriverDb(`tms-sos-${String(Math.random())}`);
    await claimLocalTrips(db, 'driver-1');
  });
  afterEach(async () => {
    cleanup();
    await db.delete();
  });

  const show = (hasOpenShift: boolean) => {
    render(
      <EmergencyBar
        db={db}
        hasOpenShift={hasOpenShift}
        hotline="0900000000"
        isOnline={false}
        captureLocation={() => Promise.resolve(null)}
        onQueued={() => undefined}
      />,
    );
  };
  const sosButton = () => screen.getByRole('button', { name: vi.emergency.sos });
  const wait = (ms: number) => new Promise((resolve) => setTimeout(resolve, ms));

  it('bấm nhả sớm thì không gửi', async () => {
    show(true);
    fireEvent.pointerDown(sosButton());
    fireEvent.pointerUp(sosButton());
    await wait(SOS_HOLD_MS + 200);

    expect(await db.outbox.count()).toBe(0);
  }, 10_000);

  it('giữ 2 giây: ghi SOS_RAISED, báo chưa gửi được và có nút gọi số trực', async () => {
    show(true);
    fireEvent.pointerDown(sosButton());

    await waitFor(
      async () => {
        expect(await db.outbox.count()).toBe(1);
      },
      { timeout: SOS_HOLD_MS + 2000 },
    );
    expect(screen.getByRole('alert').textContent).toBe(vi.emergency.offline);
    expect(screen.getByRole('link', { name: vi.emergency.call }).getAttribute('href')).toBe(
      'tel:0900000000',
    );
  }, 10_000);

  it('Đ-19 lời nhắc gọi số trực còn sau khi mở lại ứng dụng và khi đã hết ca, tới khi bấm Đã hiểu', async () => {
    await raiseSos(db, null);
    await db.outbox.clear();
    show(false);

    expect(await screen.findByRole('link', { name: vi.emergency.call })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: vi.actions.dismiss }));
    await waitFor(() => {
      expect(screen.queryByRole('link', { name: vi.emergency.call })).toBeNull();
    });
  });

  it('BR27_ngoaiCa_khongHienNutSos', () => {
    show(false);

    expect(screen.queryByRole('button', { name: vi.emergency.sos })).toBeNull();
  });
});
