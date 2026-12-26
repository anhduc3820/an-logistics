import { useLiveQuery } from 'dexie-react-hooks';
import { useCallback, useEffect, useMemo, useState } from 'react';
import { v7 as uuidv7 } from 'uuid';
import { deletePushSubscription, type DriverBootstrapData, logoutDriver } from './api/driverApi.js';
import {
  blobsOf,
  countForeignEvents,
  driverDb,
  eventsOf,
  getOrCreateDbDeviceId,
  isPendingOverdue,
  type OutboxStatus,
  readOwner,
  recordDriverAction,
} from './db/driverDb.js';
import { captureActionLocation, ShiftLocationWatcher } from './location/locationService.js';
import { recordWithLocation } from './location/recordWithLocation.js';
import { isIosStandaloneBlocked } from './pwa/installDetection.js';
import { tripIdFromUrl } from './pwa/pushMessage.js';
import { registerDriverServiceWorker, type SwUpdateHandle } from './pwa/registerSw.js';
import { ConsentScreen } from './screens/ConsentScreen.js';
import { LOCAL_SHIFT_KEY } from './trips/localEffects.js';
import { isPhotoLoss } from './trips/photoRetake.js';
import { useInShift } from './trips/useInShift.js';
import { type DriverTab } from './screens/EmergencyBar.js';
import { DriverHomeScreen } from './screens/DriverHomeScreen.js';
import { DriverLoginScreen } from './screens/DriverLoginScreen.js';
import { ChangePasswordScreen } from './screens/ChangePasswordScreen.js';
import { InstallGuideScreen } from './screens/InstallGuideScreen.js';
import { type LogoutConsent } from './screens/LogoutControl.js';
import { TripDetailScreen } from './screens/TripDetailScreen.js';
import { UpdateRequiredScreen } from './screens/UpdateRequiredScreen.js';
import { type SessionOutcome, resolveSession } from './session/resolveSession.js';
import { endSession, forgetSession, saveCachedSession } from './session/sessionCache.js';
import { type LogoutCheck } from './sync/handover.js';
import { DriverSyncEngine, SYNC_INTERVAL_MS } from './sync/syncEngine.js';
import { vi } from './vi.js';

type ScreenState = 'loading' | 'install-guide' | 'storage-error' | SessionOutcome['screen'];

/** Không vào được chuyến nhưng vẫn phải gửi SOS đang chờ (EP-004-V26, EP-008-V01). */
const SOS_ONLY_SCREENS: ReadonlySet<ScreenState> = new Set(['upgrade-required', 'change-password']);

/** Việc của người đang dùng máy; việc của người khác đếm riêng. */
const ownEvents = async (status: OutboxStatus) =>
  eventsOf(driverDb, await readOwner(driverDb), [status]);

/** IndexedDB không mở hoặc không nâng cấp được (thường do máy hết bộ nhớ): báo rõ, dữ liệu cũ vẫn còn. */
const openSession = (): Promise<SessionOutcome | { screen: 'storage-error' }> =>
  resolveSession(driverDb).catch(() => ({ screen: 'storage-error' as const }));

export function App() {
  const iosBlocked = isIosStandaloneBlocked();
  const [screen, setScreen] = useState<ScreenState>(() =>
    iosBlocked ? 'install-guide' : 'loading',
  );
  const [driverName, setDriverName] = useState('');
  const [bootstrap, setBootstrap] = useState<DriverBootstrapData | null>(null);
  const [isOnline, setIsOnline] = useState(() =>
    typeof navigator !== 'undefined' ? navigator.onLine : true,
  );
  const [swUpdate, setSwUpdate] = useState<SwUpdateHandle | null>(null);
  const [isSyncing, setIsSyncing] = useState(false);
  // Mở từ thông báo đẩy khi ứng dụng đang đóng: ?trip=<id>
  const [openTripId, setOpenTripId] = useState<string | null>(() =>
    tripIdFromUrl(window.location.search),
  );
  const [tab, setTab] = useState<DriverTab>('trips');
  const [homeNotice, setHomeNotice] = useState<string | null>(null);
  const [hasConflict, setHasConflict] = useState(false);
  const [handedOverCount, setHandedOverCount] = useState(0);

  const pendingCount = useLiveQuery(async () => (await ownEvents('PENDING')).length, []) ?? 0;
  const rejectedCount = useLiveQuery(async () => (await ownEvents('REJECTED')).length, []) ?? 0;
  const quarantinedCount =
    useLiveQuery(
      async () => (await ownEvents('QUARANTINED')).filter((e) => !isPhotoLoss(e)).length,
      [],
    ) ?? 0;
  const lostPhotoCount =
    useLiveQuery(
      async () => (await blobsOf(driverDb, await readOwner(driverDb), 'FAILED')).length,
      [],
    ) ?? 0;
  const foreignCount = useLiveQuery(() => countForeignEvents(driverDb), []) ?? 0;
  const warnMinutes = bootstrap?.settings.syncPendingWarnMin ?? 30;
  const pendingOverdue =
    useLiveQuery(() => isPendingOverdue(driverDb, warnMinutes), [warnMinutes]) ?? false;

  const showSession = useCallback((outcome: SessionOutcome | { screen: 'storage-error' }) => {
    if ('bootstrap' in outcome) {
      setDriverName(outcome.driverName);
      setBootstrap(outcome.bootstrap);
    }
    setScreen(outcome.screen);
  }, []);

  const reopenSession = useCallback(() => {
    void openSession().then(showSession);
  }, [showSession]);

  const syncEngine = useMemo(
    () =>
      new DriverSyncEngine(driverDb, undefined, {
        onUpgradeRequired: () => {
          setScreen('upgrade-required');
        },
        onConflict: () => {
          setHasConflict(true);
        },
        onUnauthorized: () => {
          setOpenTripId(null);
          setHomeNotice(null);
          setHasConflict(false);
          setHandedOverCount(0);
          setBootstrap(null);
          setScreen('login');
          void forgetSession(driverDb);
        },
        onPasswordChangeRequired: reopenSession,
        onSyncStateChange: (syncing) => {
          setIsSyncing(syncing);
        },
        onHandedOver: (count) => {
          setHandedOverCount((prev) => prev + count);
        },
      }),
    [reopenSession],
  );

  const locationWatcher = useMemo(
    () =>
      new ShiftLocationWatcher({
        db: driverDb,
        onSamplesQueued: () => {
          if (navigator.onLine) {
            void syncEngine.syncNow();
          }
        },
      }),
    [syncEngine],
  );

  useEffect(() => {
    if (screen === 'home' && bootstrap) {
      void saveCachedSession(driverDb, { driverName, bootstrap });
    }
  }, [screen, driverName, bootstrap]);

  // Đã đọc ?trip= rồi thì bỏ khỏi địa chỉ, để tải lại không mở lại chuyến cũ
  useEffect(() => {
    if (tripIdFromUrl(window.location.search)) {
      window.history.replaceState(null, '', window.location.pathname);
    }
  }, []);

  useEffect(() => {
    // sw.js chỉ có sau khi build: máy phát triển đăng ký sẽ nhận index.html và báo sai MIME
    if (!import.meta.env.DEV) registerDriverServiceWorker(setSwUpdate);
  }, []);

  useEffect(() => {
    const onOnline = () => {
      setIsOnline(true);
    };
    const onOffline = () => {
      setIsOnline(false);
    };
    window.addEventListener('online', onOnline);
    window.addEventListener('offline', onOffline);
    return () => {
      window.removeEventListener('online', onOnline);
      window.removeEventListener('offline', onOffline);
    };
  }, []);

  useEffect(() => {
    if (screen !== 'home') {
      syncEngine.stop();
      return;
    }
    syncEngine.start();
    void syncEngine.syncNow();
    return () => {
      syncEngine.stop();
    };
  }, [screen, syncEngine]);

  useEffect(() => {
    if (!SOS_ONLY_SCREENS.has(screen)) {
      return;
    }
    const send = () => {
      if (navigator.onLine) {
        void syncEngine.sendWaitingSos();
      }
    };
    send();
    const timer = setInterval(send, SYNC_INTERVAL_MS);
    return () => {
      clearInterval(timer);
    };
  }, [screen, syncEngine]);

  useEffect(() => {
    if (iosBlocked) {
      return;
    }
    const state = { cancelled: false };
    void (async () => {
      const outcome = await openSession();
      if (!state.cancelled) {
        showSession(outcome);
      }
    })();
    return () => {
      state.cancelled = true;
    };
  }, [iosBlocked, showSession]);

  useEffect(() => {
    const inActiveShift = screen === 'home' && Boolean(bootstrap?.openShift);
    const hasActiveConsent = screen === 'home' && Boolean(bootstrap?.consent.active);
    locationWatcher.updateState({ inActiveShift, hasActiveConsent });
    return () => {
      void locationWatcher.stopAndFlush(false);
    };
  }, [screen, bootstrap?.openShift, bootstrap?.consent.active, locationWatcher]);

  const handleEndShift = async () => {
    const hasActiveConsent = Boolean(bootstrap?.consent.active);
    const inActiveShift = Boolean(bootstrap?.openShift);
    // Vị trí đã gom phải đứng trước sự kiện kết thúc ca
    await locationWatcher.stopAndFlush(hasActiveConsent);
    const eventId = uuidv7();
    const { located } = await recordWithLocation({
      db: driverDb,
      eventId,
      captureLocation: () => captureActionLocation({ inActiveShift, hasActiveConsent }),
      record: (location) =>
        recordDriverAction(driverDb, { type: 'SHIFT_ENDED', location, payload: {} }, () =>
          driverDb.meta.delete(LOCAL_SHIFT_KEY),
        ),
      onReady: () => undefined,
    });
    await located;
    const openShift = bootstrap?.openShift ?? null;
    setBootstrap((prev) => (prev ? { ...prev, openShift: null } : prev));
    if (navigator.onLine) {
      await syncEngine.syncAndWait();
    }
    // Sự kiện bị từ chối có thể đã rời máy vì vừa bàn giao cho văn phòng
    const rejected = syncEngine.wasRefused(eventId);
    if (rejected) {
      setBootstrap((prev) => (prev ? { ...prev, openShift } : prev));
    }
    return !rejected;
  };

  const trySync = useCallback(() => {
    if (navigator.onLine) {
      void syncEngine.syncNow();
    }
  }, [syncEngine]);

  useEffect(() => {
    const container = 'serviceWorker' in navigator ? navigator.serviceWorker : null;
    const onMessage = (event: MessageEvent) => {
      const data = event.data as { type?: string; tripId?: string | null } | null;
      if (data?.type === 'OPEN_TRIP') {
        setOpenTripId(data.tripId ?? null);
        trySync();
      }
    };
    container?.addEventListener('message', onMessage);
    return () => {
      container?.removeEventListener('message', onMessage);
    };
  }, [trySync]);

  // Bắt đầu chuyến xong chưa tải lại phiên thì vẫn phải ghi được vị trí
  const inShift = useInShift(driverDb, Boolean(bootstrap?.openShift));
  const consented = Boolean(bootstrap?.consent.active);
  const captureLocation = useCallback(
    () => captureActionLocation({ inActiveShift: inShift, hasActiveConsent: consented }),
    [inShift, consented],
  );

  const syncStatus = {
    isOnline,
    pendingCount,
    pendingOverdue,
    warnMinutes,
    quarantinedCount,
    lostPhotoCount,
    foreignCount,
    handedOverCount,
    onDismissHandedOver: () => {
      setHandedOverCount(0);
    },
    conflict: hasConflict,
    onDismissConflict: () => {
      setHasConflict(false);
    },
  };

  const handleSyncNow = () => {
    void syncEngine.syncNow('manual');
  };

  const handleLogout = async (consent: LogoutConsent): Promise<LogoutCheck> => {
    // Lỗi ngoài dự kiến (thường là bộ nhớ máy): giữ mọi thứ và chờ
    const check = await syncEngine
      .syncForLogout(consent.giveUpPhotos)
      .catch((): LogoutCheck => ({ state: 'WAITING' }));
    if (check.state !== 'READY' || check.left > consent.left) {
      return check;
    }
    syncEngine.stop();
    try {
      // Người sau dùng máy này không được nhận thông báo của người trước
      await deletePushSubscription(await getOrCreateDbDeviceId(driverDb)).catch(() => undefined);
      await logoutDriver();
    } finally {
      await endSession(driverDb);
      setOpenTripId(null);
      setHomeNotice(null);
      setHasConflict(false);
      setHandedOverCount(0);
      setBootstrap(null);
      setDriverName('');
      setScreen('login');
    }
    return check;
  };

  if (screen === 'install-guide') {
    return (
      <InstallGuideScreen
        iosBlocked={iosBlocked}
        onContinue={() => {
          setScreen('login');
        }}
      />
    );
  }

  if (screen === 'upgrade-required') {
    return <UpdateRequiredScreen db={driverDb} />;
  }

  if (screen === 'login') {
    return (
      <DriverLoginScreen
        onSuccess={reopenSession}
        onShowInstallGuide={() => {
          setScreen('install-guide');
        }}
      />
    );
  }

  if (screen === 'change-password') {
    return (
      <ChangePasswordScreen
        db={driverDb}
        isOnline={isOnline}
        onDone={reopenSession}
        onLogout={handleLogout}
      />
    );
  }

  if (screen === 'consent') {
    return (
      <ConsentScreen
        onResolved={(granted) => {
          setBootstrap((prev) =>
            prev
              ? {
                  ...prev,
                  consent: {
                    ...prev.consent,
                    active: granted,
                    grantedAt: granted ? new Date().toISOString() : prev.consent.grantedAt,
                  },
                }
              : prev,
          );
          setScreen('home');
        }}
      />
    );
  }

  if (screen === 'home' && bootstrap && openTripId) {
    return (
      <TripDetailScreen
        key={openTripId}
        db={driverDb}
        tripId={openTripId}
        onBack={() => {
          setOpenTripId(null);
        }}
        sync={syncStatus}
        rejectReasons={bootstrap.reasonCodes.filter((r) => r.groupCode === 'REJECT')}
        skipReasons={bootstrap.reasonCodes.filter((r) => r.groupCode === 'SKIP')}
        issueReasons={bootstrap.reasonCodes.filter((r) => r.groupCode === 'ISSUE')}
        failReasons={bootstrap.reasonCodes.filter((r) => r.groupCode === 'FAILED')}
        incidentReasons={bootstrap.reasonCodes.filter((r) => r.groupCode === 'INCIDENT')}
        hotline={bootstrap.settings.sosHotline}
        hasOpenShift={Boolean(bootstrap.openShift)}
        captureLocation={captureLocation}
        onQueued={trySync}
        onRejected={() => {
          setHomeNotice(vi.actions.rejectSent);
          setOpenTripId(null);
        }}
        onTab={(next) => {
          setTab(next);
          setOpenTripId(null);
        }}
      />
    );
  }

  if (screen === 'home' && bootstrap) {
    return (
      <DriverHomeScreen
        captureLocation={captureLocation}
        onQueued={trySync}
        driverName={driverName}
        bootstrap={bootstrap}
        isOnline={isOnline}
        pendingCount={pendingCount}
        rejectedCount={rejectedCount}
        quarantinedCount={quarantinedCount}
        lostPhotoCount={lostPhotoCount}
        foreignCount={foreignCount}
        handedOverCount={handedOverCount}
        onDismissHandedOver={syncStatus.onDismissHandedOver}
        pendingOverdue={pendingOverdue}
        isSyncing={isSyncing}
        swUpdate={swUpdate}
        onSyncNow={handleSyncNow}
        onEndShift={handleEndShift}
        onConsentChanged={(active) => {
          setBootstrap((prev) => (prev ? { ...prev, consent: { ...prev.consent, active } } : prev));
        }}
        onLogout={handleLogout}
        onSessionLost={reopenSession}
        initialNotice={homeNotice}
        onOpenTrip={(id) => {
          setHomeNotice(null);
          setOpenTripId(id);
        }}
        conflict={syncStatus.conflict}
        onDismissConflict={syncStatus.onDismissConflict}
        tab={tab}
        onTab={setTab}
      />
    );
  }

  return (
    <div className="driver-shell">
      <header className="driver-header">
        <h1>{vi.appName}</h1>
      </header>
      <main className="driver-main">
        {screen === 'storage-error' ? (
          <div className="error-box" role="alert">
            {vi.storageError}
          </div>
        ) : (
          <p>{vi.loading}</p>
        )}
      </main>
    </div>
  );
}
