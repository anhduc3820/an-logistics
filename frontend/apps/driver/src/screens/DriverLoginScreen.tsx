import { useState, type SyntheticEvent } from 'react';
import { loginDriver, sendClientLogs } from '../api/driverApi.js';
import { DRIVER_APP_VERSION, getOrCreateDeviceId } from '../pwa/deviceIdentity.js';
import { vi } from '../vi.js';

interface DriverLoginScreenProps {
  onSuccess: () => void;
  onShowInstallGuide: () => void;
}

async function requestPersistentStorageAndLog(deviceId: string): Promise<void> {
  if (!('storage' in navigator) || typeof navigator.storage.persist !== 'function') {
    return;
  }
  try {
    const granted = await navigator.storage.persist();
    if (!granted) {
      await sendClientLogs(deviceId, [
        {
          level: 'WARN',
          code: 'STORAGE_PERSIST_DENIED',
          message: 'navigator.storage.persist() returned false',
          occurredAt: new Date().toISOString(),
          appVersion: DRIVER_APP_VERSION,
        },
      ]);
    }
  } catch {
    // Không chặn đăng nhập nếu trình duyệt không hỗ trợ hoặc lỗi mạng khi gửi log
  }
}

export function DriverLoginScreen({ onSuccess, onShowInstallGuide }: DriverLoginScreenProps) {
  const [phone, setPhone] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const handleSubmit = async (e: SyntheticEvent<HTMLFormElement>) => {
    e.preventDefault();
    const trimmedPhone = phone.trim();
    if (!trimmedPhone || !password) {
      setError(vi.login.invalidInput);
      return;
    }
    setError(null);
    setSubmitting(true);
    try {
      await loginDriver(trimmedPhone, password);
      const deviceId = getOrCreateDeviceId();
      void requestPersistentStorageAndLog(deviceId);
      onSuccess();
    } catch {
      setError(vi.login.failed);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="driver-shell">
      <header className="driver-header">
        <h1>{vi.appName}</h1>
      </header>

      <main className="driver-main">
        <form className="card" onSubmit={(e) => void handleSubmit(e)} noValidate>
          <h2>{vi.login.title}</h2>

          {error && (
            <div className="error-box" role="alert">
              {error}
            </div>
          )}

          <div className="field">
            <label htmlFor="driver-phone">{vi.login.phoneLabel}</label>
            <input
              id="driver-phone"
              type="tel"
              inputMode="tel"
              autoComplete="tel"
              placeholder={vi.login.phonePlaceholder}
              value={phone}
              onChange={(e) => {
                setPhone(e.target.value);
              }}
            />
          </div>

          <div className="field">
            <label htmlFor="driver-password">{vi.login.passwordLabel}</label>
            <input
              id="driver-password"
              type="password"
              autoComplete="current-password"
              placeholder={vi.login.passwordPlaceholder}
              value={password}
              onChange={(e) => {
                setPassword(e.target.value);
              }}
            />
          </div>

          <button type="submit" className="btn-primary" disabled={submitting}>
            {submitting ? vi.login.submitting : vi.login.submit}
          </button>

          <button type="button" className="btn-secondary" onClick={onShowInstallGuide}>
            {vi.install.showGuideButton}
          </button>
        </form>
      </main>
    </div>
  );
}
