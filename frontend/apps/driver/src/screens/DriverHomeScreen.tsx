import { useState } from 'react';
import { type DriverBootstrapData, submitConsent } from '../api/driverApi.js';
import { type SwUpdateHandle } from '../pwa/registerSw.js';
import { vi } from '../vi.js';
import { CONSENT_POLICY_VERSION } from './ConsentScreen.js';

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

      <div className={`status-bar ${isOnline ? 'online' : 'offline'}`} role="status">
        <span>{isOnline ? vi.home.online : vi.home.offline}</span>
        <span>{pendingCount > 0 ? vi.home.pendingSync(pendingCount) : vi.home.allSynced}</span>
      </div>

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

      {pendingOverdue && (
        <div className="banner" role="alert">
          <span>{vi.home.pendingWarning(bootstrap.settings.syncPendingWarnMin)}</span>
        </div>
      )}

      <main className="driver-main">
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

        <section className="card">
          <p className="muted">{vi.home.tripsEmpty}</p>
        </section>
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
