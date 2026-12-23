import { useLiveQuery } from 'dexie-react-hooks';
import { useCallback, useEffect, useMemo, useState } from 'react';
import { deletePushSubscription, type DriverBootstrapData, logoutDriver } from './api/driverApi.js';
import {
  driverDb,
  getOrCreateDbDeviceId,
  hasPendingOutbox,
  isPendingOverdue,
  recordDriverAction,
} from './db/driverDb.js';
import { captureActionLocation, ShiftLocationWatcher } from './location/locationService.js';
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
import { InstallGuideScreen } from './screens/InstallGuideScreen.js';
import { TripDetailScreen } from './screens/TripDetailScreen.js';
import { UpdateRequiredScreen } from './screens/UpdateRequiredScreen.js';
import { type SessionOutcome, resolveSession } from './session/resolveSession.js';
import { forgetSession, saveCachedSession } from './session/sessionCache.js';
import { DriverSyncEngine } from './sync/syncEngine.js';
import { vi } from './vi.js';

type ScreenState = 'loading' | 'install-guide' | 'login' | 'consent' | 'home' | 'upgrade-required';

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

  const pendingCount =
    useLiveQuery(() => driverDb.outbox.where('status').equals('PENDING').count(), []) ?? 0;
  const rejectedCount =
    useLiveQuery(() => driverDb.outbox.where('status').equals('REJECTED').count(), []) ?? 0;
  const quarantinedCount =
    useLiveQuery(
      () =>
        driverDb.outbox
          .where('status')
          .equals('QUARANTINED')
          .filter((e) => !isPhotoLoss(e))
          .count(),
      [],
    ) ?? 0;
  const lostPhotoCount =
    useLiveQuery(() => driverDb.blobs.where('status').equals('FAILED').count(), []) ?? 0;
  const warnMinutes = bootstrap?.settings.syncPendingWarnMin ?? 30;
  const pendingOverdue =
    useLiveQuery(() => isPendingOverdue(driverDb, warnMinutes), [warnMinutes]) ?? false;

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
          setBootstrap(null);
          setScreen('login');
          void forgetSession(driverDb);
        },
        onSyncStateChange: (syncing) => {
          setIsSyncing(syncing);
        },
      }),
    [],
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

  const showSession = useCallback((outcome: SessionOutcome) => {
    if ('bootstrap' in outcome) {
      setDriverName(outcome.driverName);
      setBootstrap(outcome.bootstrap);
    }
    setScreen(outcome.screen);
  }, []);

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
    if (iosBlocked) {
      return;
    }
    const state = { cancelled: false };
    void (async () => {
      const outcome = await resolveSession(driverDb);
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
    const location = await captureActionLocation({
      inActiveShift: Boolean(bootstrap?.openShift),
      hasActiveConsent,
    });
    await locationWatcher.stopAndFlush(hasActiveConsent);
    const event = await recordDriverAction(driverDb, {
      type: 'SHIFT_ENDED',
      location,
      payload: {},
    });
    await driverDb.meta.delete(LOCAL_SHIFT_KEY);
    const openShift = bootstrap?.openShift ?? null;
    setBootstrap((prev) => (prev ? { ...prev, openShift: null } : prev));
    if (navigator.onLine) {
      await syncEngine.syncNow();
    }
    const rejected = (await driverDb.outbox.get(event.eventId))?.status === 'REJECTED';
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
    conflict: hasConflict,
    onDismissConflict: () => {
      setHasConflict(false);
    },
  };

  const handleSyncNow = () => {
    void syncEngine.syncNow('manual');
  };

  const handleLogout = async () => {
    if (await hasPendingOutbox(driverDb)) {
      return;
    }
    syncEngine.stop();
    try {
      // Người sau dùng máy này không được nhận thông báo của người trước
      await deletePushSubscription(await getOrCreateDbDeviceId(driverDb)).catch(() => undefined);
      await logoutDriver();
    } finally {
      await forgetSession(driverDb);
      setOpenTripId(null);
      setHomeNotice(null);
      setHasConflict(false);
      setBootstrap(null);
      setDriverName('');
      setScreen('login');
    }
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
    return <UpdateRequiredScreen />;
  }

  if (screen === 'login') {
    return (
      <DriverLoginScreen
        onSuccess={() => void resolveSession(driverDb).then(showSession)}
        onShowInstallGuide={() => {
          setScreen('install-guide');
        }}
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
        pendingOverdue={pendingOverdue}
        isSyncing={isSyncing}
        swUpdate={swUpdate}
        onSyncNow={handleSyncNow}
        onEndShift={handleEndShift}
        onConsentChanged={(active) => {
          setBootstrap((prev) => (prev ? { ...prev, consent: { ...prev.consent, active } } : prev));
        }}
        onLogout={handleLogout}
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
        <p>{vi.loading}</p>
      </main>
    </div>
  );
}
