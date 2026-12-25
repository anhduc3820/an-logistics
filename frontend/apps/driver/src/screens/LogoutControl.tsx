import { useState } from 'react';
import { Icon } from '../icons.js';
import { type LogoutCheck } from '../sync/handover.js';
import { vi } from '../vi.js';

/** Điều tài xế đã đồng ý trước khi đăng xuất. */
export interface LogoutConsent {
  giveUpPhotos: boolean;
  /** Số việc được phép nằm lại trên máy. */
  left: number;
}

/** Gửi nốt rồi đăng xuất nếu được; trả về điều còn cản hoặc cần hỏi. */
export type LogoutHandler = (consent: LogoutConsent) => Promise<LogoutCheck>;

export interface LogoutControlProps {
  onLogout: LogoutHandler;
  hotline?: string;
  disabled?: boolean;
  onBusyChange?: (busy: boolean) => void;
}

/** Nút đăng xuất kèm các câu hỏi về ảnh mất và việc còn trên máy. */
export function LogoutControl({
  onLogout,
  hotline = '',
  disabled = false,
  onBusyChange,
}: LogoutControlProps) {
  const [consent, setConsent] = useState<LogoutConsent>({ giveUpPhotos: false, left: 0 });
  const [question, setQuestion] = useState<LogoutCheck | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loggingOut, setLoggingOut] = useState(false);

  const handleLogout = async (agreed: LogoutConsent) => {
    setConsent(agreed);
    setQuestion(null);
    onBusyChange?.(true);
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
      onBusyChange?.(false);
      setLoggingOut(false);
    }
  };

  return (
    <>
      {error && (
        <div className="error-box" role="alert">
          {error}
        </div>
      )}
      <button
        type="button"
        className="btn-secondary"
        disabled={disabled || loggingOut}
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
    </>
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
