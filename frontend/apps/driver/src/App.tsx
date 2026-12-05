import { ApiError } from '@tms/api-client';
import { useCallback, useEffect, useState } from 'react';
import {
  type DriverBootstrapData,
  fetchBootstrap,
  fetchMe,
  logoutDriver,
  sendEventsBatch,
} from './api/driverApi.js';
import { v7 as uuidv7 } from 'uuid';
import { DRIVER_APP_VERSION, getOrCreateDeviceId } from './pwa/deviceIdentity.js';
import { isIosStandaloneBlocked, isStandaloneMode } from './pwa/installDetection.js';
import { registerDriverServiceWorker, type SwUpdateHandle } from './pwa/registerSw.js';
import { ConsentScreen } from './screens/ConsentScreen.js';
import { DriverHomeScreen } from './screens/DriverHomeScreen.js';
import { DriverLoginScreen } from './screens/DriverLoginScreen.js';
import { InstallGuideScreen } from './screens/InstallGuideScreen.js';
import { UpdateRequiredScreen } from './screens/UpdateRequiredScreen.js';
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

  const loadSession = useCallback(async () => {
    try {
      const [me, boot] = await Promise.all([fetchMe(), fetchBootstrap()]);
      setDriverName(me.fullName);
      setBootstrap(boot);
      // Nếu chưa từng đồng ý vị trí (chưa có grantedAt và chưa rút) → hiện màn hình xin đồng ý trước GPS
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

  const handleEndShift = async () => {
    const deviceId = getOrCreateDeviceId();
    const res = await sendEventsBatch(deviceId, [
      {
        eventId: uuidv7(),
        type: 'SHIFT_ENDED',
        deviceTime: new Date().toISOString(),
        appVersion: DRIVER_APP_VERSION,
        payload: {},
      },
    ]);
    if (res.upgradeRequired) {
      setScreen('upgrade-required');
      return;
    }
    setBootstrap((prev) => (prev ? { ...prev, openShift: null } : prev));
  };

  const handleSyncNow = () => {
    setIsSyncing(true);
    void loadSession().finally(() => {
      setIsSyncing(false);
    });
  };

  const handleLogout = async () => {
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
        pendingCount={0}
        rejectedCount={0}
        pendingOverdue={false}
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
