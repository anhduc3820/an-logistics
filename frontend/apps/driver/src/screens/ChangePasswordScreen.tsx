import { ApiError } from '@tms/api-client';
import { useLiveQuery } from 'dexie-react-hooks';
import { type SyntheticEvent, useState } from 'react';
import { changePassword, fetchMe } from '../api/driverApi.js';
import { type TmsDriverDb } from '../db/driverDb.js';
import { readSosNotice } from '../trips/sosNotice.js';
import { vi } from '../vi.js';
import { LogoutControl, type LogoutHandler } from './LogoutControl.js';
import { SosNoticeCard } from './SosNoticeCard.js';

const MIN_LENGTH = 8;

const REFUSALS: Readonly<Record<string, string>> = {
  INVALID_CURRENT_PASSWORD: vi.password.wrongCurrent,
  PASSWORD_TOO_SHORT: vi.password.tooShort,
  COMMON_PASSWORD: vi.password.common,
  PASSWORD_UNCHANGED: vi.password.unchanged,
};

function inputError(current: string, next: string, confirm: string): string | null {
  if (!current || !next || !confirm) return vi.password.missing;
  if (next.length < MIN_LENGTH) return vi.password.tooShort;
  if (next !== confirm) return vi.password.mismatch;
  return next === current ? vi.password.unchanged : null;
}

export interface ChangePasswordFormProps {
  /** Còn mật khẩu do quản trị đặt: cờ ở `/me` cho biết đã đổi xong chưa. */
  forced: boolean;
  isOnline: boolean;
  onChanged: () => void;
  onSessionLost: () => void;
}

/** Đổi mật khẩu (PLT-01). Mật khẩu chỉ nằm trong ô nhập, không lưu và không ghi log. */
export function ChangePasswordForm({
  forced,
  isOnline,
  onChanged,
  onSessionLost,
}: ChangePasswordFormProps) {
  const [current, setCurrent] = useState('');
  const [next, setNext] = useState('');
  const [confirm, setConfirm] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  const finish = () => {
    setCurrent('');
    setNext('');
    setConfirm('');
    onChanged();
  };

  const handleError = async (err: unknown) => {
    if (err instanceof ApiError && err.status < 500) {
      if (err.status === 401) {
        onSessionLost();
      } else {
        setError(REFUSALS[err.errors[0]?.code ?? ''] ?? vi.password.failed);
      }
      return;
    }
    // Mất kết nối, hoặc proxy hay máy chủ lỗi (5xx): có thể đã đổi xong
    const me = forced ? await fetchMe().catch(() => null) : null;
    if (me && !me.mustChangePassword) {
      finish();
    } else {
      setError(vi.password.unknown);
    }
  };

  const handleSubmit = async (e: SyntheticEvent<HTMLFormElement>) => {
    e.preventDefault();
    const wrong = inputError(current, next, confirm);
    setError(wrong);
    if (wrong) {
      return;
    }
    setSaving(true);
    try {
      await changePassword(current, next);
      finish();
    } catch (err) {
      await handleError(err);
    } finally {
      setSaving(false);
    }
  };

  const fields = [
    ['current', vi.password.current, 'current-password', current, setCurrent],
    ['next', vi.password.next, 'new-password', next, setNext],
    ['confirm', vi.password.confirm, 'new-password', confirm, setConfirm],
  ] as const;

  return (
    <form onSubmit={(e) => void handleSubmit(e)} noValidate>
      {error && (
        <div className="error-box" role="alert">
          {error}
        </div>
      )}
      {fields.map(([id, label, autoComplete, value, setValue]) => (
        <div className="field" key={id}>
          <label htmlFor={`password-${id}`}>{label}</label>
          <input
            id={`password-${id}`}
            type="password"
            autoComplete={autoComplete}
            value={value}
            onChange={(e) => {
              setValue(e.target.value);
            }}
          />
        </div>
      ))}
      <p className="muted">{vi.password.otherDevices}</p>
      {!isOnline && <p>{vi.password.offline}</p>}
      <button type="submit" className="btn-primary" disabled={saving || !isOnline}>
        {saving ? vi.password.saving : vi.password.submit}
      </button>
    </form>
  );
}

export interface ChangePasswordScreenProps {
  db: TmsDriverDb;
  isOnline: boolean;
  /** Đã đổi xong hoặc hết phiên: hỏi lại máy chủ xem đi đâu tiếp. */
  onDone: () => void;
  onLogout: LogoutHandler;
}

/** Bắt buộc trước khi vào chuyến khi mật khẩu do quản trị đặt (tab 7). SOS đang chờ vẫn được gửi ở nền. */
export function ChangePasswordScreen({
  db,
  isOnline,
  onDone,
  onLogout,
}: ChangePasswordScreenProps) {
  const hotline = useLiveQuery(() => readSosNotice(db), [db])?.hotline;
  return (
    <div className="driver-shell">
      <header className="driver-header">
        <h1>{vi.appName}</h1>
      </header>
      <main className="driver-main">
        <SosNoticeCard db={db} />
        <section className="card">
          <h2>{vi.password.forcedTitle}</h2>
          <p>{vi.password.forcedIntro}</p>
          <ChangePasswordForm
            forced
            isOnline={isOnline}
            onChanged={onDone}
            onSessionLost={onDone}
          />
        </section>
        <section className="card">
          <LogoutControl onLogout={onLogout} hotline={hotline ?? ''} />
        </section>
      </main>
    </div>
  );
}
