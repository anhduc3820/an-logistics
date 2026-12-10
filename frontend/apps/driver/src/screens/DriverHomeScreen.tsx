import { useState } from 'react';
import {
  type DriverBootstrapData,
  type DriverEventLocationInput,
  submitConsent,
} from '../api/driverApi.js';
import { driverDb } from '../db/driverDb.js';
import { VAPID_PUBLIC_KEY } from '../pwa/pushRegistration.js';
import { type SwUpdateHandle } from '../pwa/registerSw.js';
import { vi } from '../vi.js';
import { CONSENT_POLICY_VERSION } from './ConsentScreen.js';
import { EmergencyBar } from './EmergencyBar.js';
import { PushOptIn } from './PushOptIn.js';
import { SyncStatusBar } from './SyncStatusBar.js';
import { TripList } from './TripList.js';

interface DriverHomeScreenProps {
  driverName: string;
  bootstrap: DriverBootstrapData;
  isOnline: boolean;
  pendingCount: number;
  rejectedCount: number;
  pendingOverdue: boolean;
  isSyncing: boolean;
  swUpdate: SwUpdateHandle | null;
  onSyncNow: () => void;
  onEndShift: () => Promise<void>;
  onConsentChanged: (active: boolean) => void;
  onLogout: () => Promise<void>;
  onOpenTrip: (tripId: string) => void;
  conflict: boolean;
  onDismissConflict: () => void;
  captureLocation: () => Promise<DriverEventLocationInput | null>;
  onQueued: () => void;
}

export function DriverHomeScreen({
  driverName,
  bootstrap,
  isOnline,
  pendingCount,
  rejectedCount,
  pendingOverdue,
  isSyncing,
  swUpdate,
  onSyncNow,
  onEndShift,
  onConsentChanged,
  onLogout,
  onOpenTrip,
  conflict,
  onDismissConflict,
  captureLocation,
  onQueued,
}: DriverHomeScreenProps) {
  const [notice, setNotice] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const handleToggleConsent = async () => {
    setBusy(true);
    setError(null);
    const nextActive = !bootstrap.consent.active;
    try {
      await submitConsent(nextActive ? 'GRANT' : 'WITHDRAW', CONSENT_POLICY_VERSION);
      onConsentChanged(nextActive);
    } catch {
      setError(vi.consent.error);
    } finally {
      setBusy(false);
    }
  };

  const handleEndShiftClick = async () => {
    setBusy(true);
    setError(null);
    try {
      await onEndShift();
      setNotice(vi.home.endShiftConfirm);
    } finally {
      setBusy(false);
    }
  };

  const handleLogoutClick = async () => {
    if (pendingCount > 0) {
      setError(vi.home.logoutBlockedPending);
      return;
    }
    if (rejectedCount > 0) {
      setError(vi.home.logoutBlockedRejected);
      return;
    }
    setBusy(true);
    setError(null);
    try {
      await onLogout();
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="driver-shell">
      <header className="driver-header">
        <h1>{driverName || vi.appName}</h1>
        <button
          type="button"
          className="btn-compact"
          disabled={busy}
          onClick={() => void handleLogoutClick()}
        >
          {vi.home.logout}
        </button>
      </header>

      <SyncStatusBar
        isOnline={isOnline}
        pendingCount={pendingCount}
        pendingOverdue={pendingOverdue}
        warnMinutes={bootstrap.settings.syncPendingWarnMin}
        conflict={conflict}
        onDismissConflict={onDismissConflict}
      />

      {swUpdate && (
        <div className="banner" role="alert">
          <span>{vi.home.updateAvailable}</span>
          <button
            type="button"
            className="btn-secondary"
            style={{ width: 'auto' }}
            onClick={swUpdate.applyUpdate}
          >
            {vi.home.updateNow}
          </button>
        </div>
      )}

      <main className="driver-main">
        <EmergencyBar
          db={driverDb}
          hasOpenShift={Boolean(bootstrap.openShift)}
          hotline={bootstrap.settings.sosHotline}
          isOnline={isOnline}
          reasons={bootstrap.reasonCodes.filter((r) => r.groupCode === 'INCIDENT')}
          captureLocation={captureLocation}
          onQueued={onQueued}
        />
        {error && (
          <div className="error-box" role="alert">
            {error}
          </div>
        )}
        {notice && <div className="info-box">{notice}</div>}
        {rejectedCount > 0 && (
          <div className="error-box" role="alert">
            {vi.home.rejectedCount(rejectedCount)}
          </div>
        )}

        <section className="card">
          <h2>{bootstrap.openShift ? vi.home.shiftOpen : vi.home.shiftClosed}</h2>
          <p className="muted">
            {bootstrap.consent.active ? vi.home.consentActive : vi.home.consentInactive}
          </p>
          {bootstrap.settings.sosHotline && (
            <p className="muted">
              {vi.home.hotlineLabel}: <strong>{bootstrap.settings.sosHotline}</strong>
            </p>
          )}
          <button
            type="button"
            className="btn-secondary"
            disabled={busy}
            onClick={() => void handleToggleConsent()}
          >
            {bootstrap.consent.active ? vi.home.withdrawConsent : vi.home.grantConsent}
          </button>
          {bootstrap.openShift && (
            <button
              type="button"
              className="btn-danger"
              disabled={busy}
              onClick={() => void handleEndShiftClick()}
            >
              {vi.home.endShift}
            </button>
          )}
        </section>

        <PushOptIn publicKey={VAPID_PUBLIC_KEY} />
        <TripList db={driverDb} onOpen={onOpenTrip} />
      </main>

      <div className="sticky-bottom">
        <button
          type="button"
          className="btn-primary"
          disabled={isSyncing || !isOnline}
          onClick={onSyncNow}
        >
          {isSyncing ? vi.home.syncing : vi.home.syncNow}
        </button>
      </div>
    </div>
  );
}
