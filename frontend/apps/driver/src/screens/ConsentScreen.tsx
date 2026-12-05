import { useState } from 'react';
import { submitConsent } from '../api/driverApi.js';
import { vi } from '../vi.js';

export const CONSENT_POLICY_VERSION = '1.0';

interface ConsentScreenProps {
  onResolved: (granted: boolean) => void;
}

/**
 * Màn hình xin đồng ý xử lý vị trí theo BR-28 (PLT-06): luôn hiển thị TRƯỚC khi ứng dụng gọi bất kỳ
 * API vị trí nào của trình duyệt. Từ chối không chặn tài xế sử dụng ứng dụng.
 */
export function ConsentScreen({ onResolved }: ConsentScreenProps) {
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const handleAccept = async () => {
    setSaving(true);
    setError(null);
    try {
      await submitConsent('GRANT', CONSENT_POLICY_VERSION);
      onResolved(true);
    } catch {
      setError(vi.consent.error);
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="driver-shell">
      <header className="driver-header">
        <h1>{vi.appName}</h1>
      </header>

      <main className="driver-main">
        <section className="card">
          <h2>{vi.consent.title}</h2>
          <p>{vi.consent.intro}</p>
          <ul>
            {vi.consent.bullets.map((bullet) => (
              <li key={bullet}>{bullet}</li>
            ))}
          </ul>
          {error && (
            <div className="error-box" role="alert">
              {error}
            </div>
          )}
        </section>
      </main>

      <div
        className="sticky-bottom"
        style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}
      >
        <button
          type="button"
          className="btn-primary"
          disabled={saving}
          onClick={() => void handleAccept()}
        >
          {saving ? vi.consent.saving : vi.consent.accept}
        </button>
        <button
          type="button"
          className="btn-secondary"
          disabled={saving}
          onClick={() => {
            onResolved(false);
          }}
        >
          {vi.consent.decline}
        </button>
      </div>
    </div>
  );
}
