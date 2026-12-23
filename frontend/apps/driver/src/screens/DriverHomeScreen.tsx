import { useLiveQuery } from 'dexie-react-hooks';
import { useState } from 'react';
import {
  type DriverBootstrapData,
  type DriverEventLocationInput,
  submitConsent,
} from '../api/driverApi.js';
import { driverDb } from '../db/driverDb.js';
import { type SwUpdateHandle } from '../pwa/registerSw.js';
import { type LogoutCheck } from '../sync/handover.js';
import { vi } from '../vi.js';
import { CONSENT_POLICY_VERSION } from './ConsentScreen.js';
import { applyTextSize, isLargeText } from '../textSize.js';
import { type DriverTab, EmergencyBar, IncidentReport } from './EmergencyBar.js';
import { PushOptIn } from './PushOptIn.js';
import { LostPhotos } from './LostPhotos.js';
import { SyncStatusBar } from './SyncStatusBar.js';
import { TripList } from './TripList.js';
import { Icon } from '../icons.js';

/** Điều tài xế đã đồng ý trước khi đăng xuất. */
export interface LogoutConsent {
  giveUpPhotos: boolean;
  /** Số việc được phép nằm lại trên máy. */
  left: number;
}

export interface DriverHomeScreenProps {
  driverName: string;
  bootstrap: DriverBootstrapData;
  isOnline: boolean;
  pendingCount: number;
  rejectedCount: number;
  /** Sự kiện máy chủ không xử lý được, giữ lại trên máy. */
  quarantinedCount?: number;
  lostPhotoCount?: number;
  /** Việc của tài xế khác còn trên máy này. */
  foreignCount?: number;
  pendingOverdue: boolean;
  isSyncing: boolean;
  swUpdate: SwUpdateHandle | null;
  onSyncNow: () => void;
  /** Trả false khi máy chủ từ chối sự kiện kết ca. */
  onEndShift: () => Promise<boolean>;
  onConsentChanged: (active: boolean) => void;
  /** Gửi nốt rồi đăng xuất nếu được; trả về điều còn cản hoặc cần hỏi. */
  onLogout: (consent: LogoutConsent) => Promise<LogoutCheck>;
  handedOverCount?: number;
  onDismissHandedOver?: () => void;
  onOpenTrip: (tripId: string) => void;
  /** Thông báo mang từ màn hình trước, vd. vừa từ chối chuyến. */
  initialNotice?: string | null;
  conflict: boolean;
  onDismissConflict: () => void;
  captureLocation: () => Promise<DriverEventLocationInput | null>;
  onQueued: () => void;
  /** Mục đang mở; không truyền thì màn hình tự giữ. */
  tab?: DriverTab;
  onTab?: (tab: DriverTab) => void;
}

export function DriverHomeScreen({
  driverName,
  bootstrap,
  isOnline,
  pendingCount,
  rejectedCount,
  quarantinedCount = 0,
  lostPhotoCount = 0,
  foreignCount = 0,
  pendingOverdue,
  isSyncing,
  swUpdate,
  onSyncNow,
  onEndShift,
  onConsentChanged,
  onLogout,
  handedOverCount = 0,
  onDismissHandedOver,
  onOpenTrip,
  initialNotice = null,
  conflict,
  onDismissConflict,
  captureLocation,
  onQueued,
  tab: controlledTab,
  onTab,
}: DriverHomeScreenProps) {
  const [ownTab, setOwnTab] = useState<DriverTab>('trips');
  const tab = controlledTab ?? ownTab;
  const changeTab = onTab ?? setOwnTab;
  const [largeText, setLargeText] = useState(isLargeText);
  const [notice, setNotice] = useState<string | null>(initialNotice);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [consent, setConsent] = useState<LogoutConsent>({ giveUpPhotos: false, left: 0 });
  const [question, setQuestion] = useState<LogoutCheck | null>(null);
  const [loggingOut, setLoggingOut] = useState(false);

  // Máy chủ từ chối kết ca khi còn chuyến đang chạy (BR-27), nên chặn ngay trên máy
  const hasRunningTrip =
    (useLiveQuery(() =>
      driverDb.trips.filter((t) => t.status === 'IN_PROGRESS' && !t.rejected).count(),
    ) ?? 0) > 0;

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
      if (await onEndShift()) setNotice(vi.home.endShiftConfirm);
      else setError(vi.home.endShiftRejected);
    } finally {
      setBusy(false);
    }
  };

  const handleLogout = async (agreed: LogoutConsent) => {
    setConsent(agreed);
    setQuestion(null);
    setBusy(true);
    setLoggingOut(true);
    setError(null);
    try {
      const check = await onLogout(agreed);
      if (check.state === 'WAITING') {
        setError(vi.home.logoutBlockedPending);
      } else if (check.state === 'BLOCKED') {
        setError(vi.home.logoutBlockedRejected);
      } else if (
        check.state === 'PHOTOS' ||
        (check.state === 'READY' && check.left > agreed.left)
      ) {
        setQuestion(check);
      }
    } finally {
      setBusy(false);
      setLoggingOut(false);
    }
  };

  const hotline = bootstrap.settings.sosHotline;

  return (
    <div className="driver-shell">
      <header className="driver-header">
        <div>
          <h1>{driverName || vi.appName}</h1>
          <p>{bootstrap.openShift ? vi.home.shiftOpen : vi.home.shiftClosed}</p>
        </div>
      </header>

      <SyncStatusBar
        isOnline={isOnline}
        pendingCount={pendingCount}
        pendingOverdue={pendingOverdue}
        quarantinedCount={quarantinedCount}
        lostPhotoCount={lostPhotoCount}
        foreignCount={foreignCount}
        handedOverCount={handedOverCount}
        {...(onDismissHandedOver ? { onDismissHandedOver } : {})}
        warnMinutes={bootstrap.settings.syncPendingWarnMin}
        conflict={conflict}
        onDismissConflict={onDismissConflict}
        onSyncNow={onSyncNow}
        isSyncing={isSyncing}
      />

      {swUpdate && (
        <div className="banner" role="alert">
          <span>{vi.home.updateAvailable}</span>
          <button type="button" className="btn-secondary btn-inline" onClick={swUpdate.applyUpdate}>
            {vi.home.updateNow}
          </button>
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

        <LostPhotos db={driverDb} captureLocation={captureLocation} onQueued={onQueued} />

        {tab === 'trips' ? (
          <>
            <PushOptIn publicKey={bootstrap.vapidPublicKey ?? null} />
            <TripList db={driverDb} onOpen={onOpenTrip} />
            <IncidentReport
              db={driverDb}
              hasOpenShift={Boolean(bootstrap.openShift)}
              reasons={bootstrap.reasonCodes.filter((r) => r.groupCode === 'INCIDENT')}
              captureLocation={captureLocation}
              onQueued={onQueued}
            />
          </>
        ) : (
          <>
            <section className="card">
              <h2>{vi.home.shiftCard}</h2>
              {bootstrap.openShift ? (
                <>
                  <button
                    type="button"
                    className="btn-danger"
                    disabled={busy || hasRunningTrip}
                    onClick={() => void handleEndShiftClick()}
                  >
                    <Icon name="power" />
                    {vi.home.endShift}
                  </button>
                  {hasRunningTrip && <p className="muted">{vi.home.endShiftBlockedTrip}</p>}
                </>
              ) : (
                <p>{vi.home.shiftClosed}</p>
              )}
            </section>

            <section className="card">
              <h2>{vi.home.locationCard}</h2>
              <p>{bootstrap.consent.active ? vi.home.consentActive : vi.home.consentInactive}</p>
              <button
                type="button"
                className="btn-secondary"
                disabled={busy}
                onClick={() => void handleToggleConsent()}
              >
                {bootstrap.consent.active ? vi.home.withdrawConsent : vi.home.grantConsent}
              </button>
            </section>

            <section className="card">
              <h2>{vi.home.displayCard}</h2>
              <label className="toggle">
                <input
                  type="checkbox"
                  checked={largeText}
                  onChange={(e) => {
                    applyTextSize(e.target.checked);
                    setLargeText(e.target.checked);
                  }}
                />
                {vi.home.largeText}
              </label>
            </section>

            <section className="card">
              <h2>{vi.home.accountCard}</h2>
              {hotline && (
                <a className="btn-secondary" href={`tel:${hotline}`}>
                  <Icon name="phone" />
                  {vi.home.callHotline(hotline)}
                </a>
              )}
              <button
                type="button"
                className="btn-secondary"
                disabled={busy}
                onClick={() => void handleLogout({ giveUpPhotos: false, left: 0 })}
              >
                <Icon name="logout" />
                {loggingOut ? vi.home.loggingOut : vi.home.logout}
              </button>
              {question?.state === 'PHOTOS' && (
                <LogoutQuestion
                  text={vi.home.logoutPhotos(question.count)}
                  confirm={vi.home.logoutDropPhotos}
                  onConfirm={() => void handleLogout({ ...consent, giveUpPhotos: true })}
                  onBack={() => {
                    setQuestion(null);
                  }}
                />
              )}
              {question?.state === 'READY' && (
                <LogoutQuestion
                  text={vi.home.logoutLeft(question.left)}
                  hotline={question.sos ? hotline : ''}
                  confirm={vi.home.logoutAnyway}
                  onConfirm={() => void handleLogout({ ...consent, left: question.left })}
                  onBack={() => {
                    setQuestion(null);
                  }}
                />
              )}
            </section>
          </>
        )}
      </main>

      <EmergencyBar
        db={driverDb}
        hasOpenShift={Boolean(bootstrap.openShift)}
        hotline={hotline}
        isOnline={isOnline}
        captureLocation={captureLocation}
        onQueued={onQueued}
        tab={tab}
        onTab={changeTab}
      />
    </div>
  );
}

interface LogoutQuestionProps {
  text: string;
  /** Có SOS nằm lại trên máy: nhắc gọi số trực. */
  hotline?: string;
  confirm: string;
  onConfirm: () => void;
  onBack: () => void;
}

function LogoutQuestion({ text, hotline, confirm, onConfirm, onBack }: LogoutQuestionProps) {
  return (
    <div className="error-box" role="alert">
      <p>{text}</p>
      {hotline && (
        <>
          <p>{vi.home.logoutLeftSos}</p>
          <a className="btn-primary" href={`tel:${hotline}`}>
            <Icon name="phone" />
            {vi.emergency.call}
          </a>
        </>
      )}
      <button type="button" className="btn-danger" onClick={onConfirm}>
        {confirm}
      </button>
      <button type="button" className="btn-secondary" onClick={onBack}>
        {vi.home.logoutBack}
      </button>
    </div>
  );
}
