import { ApiError } from '@tms/api-client';
import { useLiveQuery } from 'dexie-react-hooks';
import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  type DriverBootstrapData,
  fetchBootstrap,
  fetchMe,
  logoutDriver,
} from './api/driverApi.js';
import { driverDb, hasPendingOutbox, isPendingOverdue, recordDriverAction } from './db/driverDb.js';
import { captureActionLocation, ShiftLocationWatcher } from './location/locationService.js';
import { isIosStandaloneBlocked, isStandaloneMode } from './pwa/installDetection.js';
import { registerDriverServiceWorker, type SwUpdateHandle } from './pwa/registerSw.js';
import { ConsentScreen } from './screens/ConsentScreen.js';
import { DriverHomeScreen } from './screens/DriverHomeScreen.js';
import { DriverLoginScreen } from './screens/DriverLoginScreen.js';
import { InstallGuideScreen } from './screens/InstallGuideScreen.js';
import { UpdateRequiredScreen } from './screens/UpdateRequiredScreen.js';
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

  const pendingCount =
    useLiveQuery(() => driverDb.outbox.where('status').equals('PENDING').count(), []) ?? 0;
  const rejectedCount =
    useLiveQuery(() => driverDb.outbox.where('status').equals('REJECTED').count(), []) ?? 0;
  const warnMinutes = bootstrap?.settings.syncPendingWarnMin ?? 30;
  const pendingOverdue =
    useLiveQuery(() => isPendingOverdue(driverDb, warnMinutes), [warnMinutes]) ?? false;

  const syncEngine = useMemo(
    () =>
      new DriverSyncEngine(driverDb, undefined, {
        onUpgradeRequired: () => {
          setScreen('upgrade-required');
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

  const loadSession = useCallback(async () => {
    try {
      const [me, boot] = await Promise.all([fetchMe(), fetchBootstrap()]);
      setDriverName(me.fullName);
      setBootstrap(boot);
      if (!boot.consent.active && !boot.consent.grantedAt && !boot.consent.withdrawnAt) {
        setScreen('consent');
      } else {
        setScreen('home');
      }
    } catch (err) {
      if (err instanceof ApiError && err.status === 426) {
        setScreen('upgrade-required');
        return;
      }
      if (!isStandaloneMode() && iosBlocked) {
        setScreen('install-guide');
      } else {
        setScreen('login');
      }
    }
  }, [iosBlocked]);

  useEffect(() => {
    registerDriverServiceWorker(setSwUpdate);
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
      try {
        const [me, boot] = await Promise.all([fetchMe(), fetchBootstrap()]);
        if (state.cancelled) return;
        setDriverName(me.fullName);
        setBootstrap(boot);
        if (!boot.consent.active && !boot.consent.grantedAt && !boot.consent.withdrawnAt) {
          setScreen('consent');
        } else {
          setScreen('home');
        }
      } catch (err) {
        if (state.cancelled) return;
        if (err instanceof ApiError && err.status === 426) {
          setScreen('upgrade-required');
        } else {
          setScreen('login');
        }
      }
    })();
    return () => {
      state.cancelled = true;
    };
  }, [iosBlocked]);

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
    await recordDriverAction(driverDb, { type: 'SHIFT_ENDED', location, payload: {} });
    setBootstrap((prev) => (prev ? { ...prev, openShift: null } : prev));
    if (navigator.onLine) {
      await syncEngine.syncNow();
    }
  };

  const handleSyncNow = () => {
    void syncEngine.syncNow();
  };

  const handleLogout = async () => {
    if (await hasPendingOutbox(driverDb)) {
      return;
    }
    syncEngine.stop();
    try {
      await logoutDriver();
    } finally {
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
        onSuccess={() => void loadSession()}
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

  if (screen === 'home' && bootstrap) {
    return (
      <DriverHomeScreen
        driverName={driverName}
        bootstrap={bootstrap}
        isOnline={isOnline}
        pendingCount={pendingCount}
        rejectedCount={rejectedCount}
        pendingOverdue={pendingOverdue}
        isSyncing={isSyncing}
        swUpdate={swUpdate}
        onSyncNow={handleSyncNow}
        onEndShift={handleEndShift}
        onConsentChanged={(active) => {
          setBootstrap((prev) => (prev ? { ...prev, consent: { ...prev.consent, active } } : prev));
        }}
        onLogout={handleLogout}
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
