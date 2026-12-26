import { useLiveQuery } from 'dexie-react-hooks';
import { useEffect, useRef, useState } from 'react';
import { type DriverEventLocationInput } from '../api/driverApi.js';
import { type LocalBlob, type TmsDriverDb } from '../db/driverDb.js';
import { recordWithLocation } from '../location/recordWithLocation.js';
import { raiseSos, reportIncident } from '../trips/exceptionActions.js';
import {
  confirmSos,
  readSosNotice,
  SOS_ANSWER_WAIT_MS,
  type SosNotice,
  type SosState,
  sosText,
} from '../trips/sosNotice.js';
import { useInShift } from '../trips/useInShift.js';
import { newEventId } from '../trips/stopActions.js';
import { vi } from '../vi.js';
import { buildChecked, captureErrorText, PhotoList, stampFor } from './ProofParts.js';
import { ReasonSelect } from './ReasonSelect.js';
import { type RejectReason } from './TripActions.js';
import { Icon } from '../icons.js';

/** Giữ nút đủ lâu mới gửi SOS, tránh bấm nhầm (tab 5). */
export const SOS_HOLD_MS = 2000;
const SOS_LOCATION_WAIT_MS = 500;

export type DriverTab = 'trips' | 'shift';

interface EmergencyBarProps {
  db: TmsDriverDb;
  hotline: string;
  isOnline: boolean;
  captureLocation: () => Promise<DriverEventLocationInput | null>;
  onQueued: () => void;
  tab?: DriverTab;
  onTab?: ((tab: DriverTab) => void) | undefined;
}

/** Đã quá `SOS_ANSWER_WAIT_MS` từ lúc bấm; tính từ giờ đã lưu nên mở lại ứng dụng không đếm lại từ đầu. */
function useAnswerOverdue(since: number | null): boolean {
  const [overdueSince, setOverdueSince] = useState<number | null>(null);
  useEffect(() => {
    if (since === null) {
      return;
    }
    // Đồng hồ máy bị chỉnh lùi thì cũng không chờ quá 30 giây
    const left = Math.min(Math.max(since + SOS_ANSWER_WAIT_MS - Date.now(), 0), SOS_ANSWER_WAIT_MS);
    const timer = setTimeout(setOverdueSince, left, since);
    return () => {
      clearTimeout(timer);
    };
  }, [since]);
  return since !== null && overdueSince === since;
}

/** `null`: không có SOS nào cần nhắc. */
function useSosState(
  notice: SosNotice | undefined,
  failed: boolean,
  isOnline: boolean,
): SosState | null {
  const overdue = useAnswerOverdue(notice?.unsentSince ?? null);
  if (failed) {
    return 'failed';
  }
  if (!notice?.unconfirmed) {
    return null;
  }
  if (!notice.unsent) {
    return 'received';
  }
  return !isOnline || notice.attempted || overdue ? 'offline' : 'sent';
}

/**
 * Thanh dưới: chuyển mục và nút SOS cố định, có cả khi ngoài ca (DRV-08, Đ-60 DEC-03). SOS không mở trang riêng, giữ
 * 2 giây là gửi và luôn kèm nút gọi số trực (Đ-19). Lời báo theo việc máy chủ hoặc văn phòng đã nhận thật hay chưa.
 */
export function EmergencyBar({
  db,
  hotline,
  isOnline,
  captureLocation,
  onQueued,
  tab = 'trips',
  onTab,
}: EmergencyBarProps) {
  // SOS đã ghi thì lời nhắc nằm trong máy, còn tới khi tài xế bấm "Đã hiểu" (Đ-19)
  const notice = useLiveQuery(() => readSosNotice(db), [db]);
  const [failed, setFailed] = useState(false);
  const state = useSosState(notice, failed, isOnline);
  const [hint, setHint] = useState(false);
  const [holding, setHolding] = useState(false);
  const timerRef = useRef<ReturnType<typeof setTimeout>>(undefined);
  const hintRef = useRef<ReturnType<typeof setTimeout>>(undefined);
  // Ca có thể đóng hoặc mở trong lúc giữ nút: dùng bản mới nhất lúc gửi (BR-28)
  const captureRef = useRef(captureLocation);
  useEffect(() => {
    captureRef.current = captureLocation;
  }, [captureLocation]);

  useEffect(
    () => () => {
      clearTimeout(timerRef.current);
      clearTimeout(hintRef.current);
    },
    [],
  );

  const cancel = () => {
    clearTimeout(timerRef.current);
    setHolding(false);
  };

  const send = async () => {
    // Không chờ định vị (tab 5): quá hạn ngắn thì gửi không kèm toạ độ
    const location = await Promise.race([
      captureRef.current().catch(() => null),
      new Promise<null>((resolve) => setTimeout(resolve, SOS_LOCATION_WAIT_MS, null)),
    ]);
    try {
      await raiseSos(db, location);
      setFailed(false);
      onQueued();
    } catch {
      setFailed(true);
    }
  };
  const hold = () => {
    cancel();
    setHint(false);
    setHolding(true);
    timerRef.current = setTimeout(() => {
      setHolding(false);
      void send();
    }, SOS_HOLD_MS);
  };
  const release = () => {
    // Nhả trước khi đủ giờ: nhắc cách dùng thay vì im lặng
    if (holding) {
      setHint(true);
      clearTimeout(hintRef.current);
      hintRef.current = setTimeout(() => {
        setHint(false);
      }, SOS_HOLD_MS);
    }
    cancel();
  };

  const tabButton = (key: DriverTab, label: string, icon: 'truck' | 'clock') => (
    <button
      type="button"
      className={`nav-item${tab === key ? ' active' : ''}`}
      aria-current={tab === key ? 'page' : undefined}
      onClick={() => {
        onTab?.(key);
      }}
    >
      <Icon name={icon} className="nav-icon" />
      {label}
    </button>
  );

  return (
    <div className="bottom-bar">
      {hint && (
        <p className="sos-panel" role="status">
          {vi.emergency.holdHint}
        </p>
      )}
      {state && (
        <div className="sos-panel">
          <p role="alert">{sosText(state, hotline)}</p>
          {hotline && (
            <a className="btn-primary" href={`tel:${hotline}`}>
              <Icon name="phone" />
              {vi.emergency.call}
            </a>
          )}
          {/* Đang gửi thì chưa có gì để hiểu: đóng sớm sẽ bỏ lỡ lời báo là chưa tới */}
          {state !== 'sent' && (
            <button
              type="button"
              className="btn-secondary"
              onClick={() => {
                setFailed(false);
                void confirmSos(db);
              }}
            >
              {vi.actions.dismiss}
            </button>
          )}
        </div>
      )}
      <nav className="bottom-nav" aria-label={vi.nav.label}>
        {tabButton('trips', vi.nav.trips, 'truck')}
        {tabButton('shift', vi.nav.shift, 'clock')}
        <button
          type="button"
          className={`nav-item sos${holding ? ' holding' : ''}`}
          aria-label={vi.emergency.sos}
          onPointerDown={hold}
          onPointerUp={release}
          onPointerLeave={cancel}
          onPointerCancel={cancel}
          onContextMenu={(e) => {
            e.preventDefault();
          }}
        >
          {vi.emergency.sosShort}
        </button>
      </nav>
    </div>
  );
}

interface IncidentReportProps {
  db: TmsDriverDb;
  hasOpenShift: boolean;
  reasons: RejectReason[];
  captureLocation: () => Promise<DriverEventLocationInput | null>;
  onQueued: () => void;
}

/** Báo sự cố trong ca (DRV-08): nút phụ, mở biểu mẫu tại chỗ. */
export function IncidentReport({
  db,
  hasOpenShift,
  reasons,
  captureLocation,
  onQueued,
}: IncidentReportProps) {
  const inShift = useInShift(db, hasOpenShift);
  const [reporting, setReporting] = useState(false);

  if (!inShift) {
    return null;
  }
  return reporting ? (
    <section className="card" aria-label={vi.emergency.title}>
      <IncidentForm
        db={db}
        reasons={reasons}
        captureLocation={captureLocation}
        onQueued={onQueued}
        onClose={() => {
          setReporting(false);
        }}
      />
    </section>
  ) : (
    <button
      type="button"
      className="btn-secondary"
      onClick={() => {
        setReporting(true);
      }}
    >
      <Icon name="alert" />
      {vi.emergency.report}
    </button>
  );
}

interface IncidentFormProps {
  db: TmsDriverDb;
  reasons: RejectReason[];
  captureLocation: () => Promise<DriverEventLocationInput | null>;
  onQueued: () => void;
  onClose: () => void;
}

function IncidentForm({ db, reasons, captureLocation, onQueued, onClose }: IncidentFormProps) {
  const eventIdRef = useRef(newEventId());
  const [type, setType] = useState('');
  const [note, setNote] = useState('');
  const [photos, setPhotos] = useState<LocalBlob[]>([]);
  const [location, setLocation] = useState<DriverEventLocationInput | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const reason = reasons.find((r) => r.code === type);
  const ready =
    !busy &&
    reason !== undefined &&
    (!reason.requiresNote || note.trim() !== '') &&
    (!reason.requiresPhoto || photos.length > 0);

  const submit = async () => {
    setBusy(true);
    try {
      const eventId = eventIdRef.current;
      await recordWithLocation({
        db,
        eventId,
        // không chụp ảnh thì chưa lấy toạ độ lần nào
        captureLocation: location ? () => Promise.resolve(location) : captureLocation,
        record: (awaiting) =>
          reportIncident(db, { eventId, incidentType: type, note, photos }, awaiting),
        onReady: onQueued,
      });
      onClose();
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <ReasonSelect id="incident-type" reasons={reasons} value={type} onChange={setType} />
      <div className="field">
        <label htmlFor="incident-note">{vi.stops.note}</label>
        <input
          id="incident-note"
          value={note}
          onChange={(e) => {
            setNote(e.target.value);
          }}
        />
      </div>
      <PhotoList
        label={vi.emergency.photo}
        photos={photos}
        stamp={stampFor('', captureLocation, setLocation)}
        onCaptured={(data, captureFallback) => {
          buildChecked(db, {
            data,
            mimeType: 'image/jpeg',
            eventId: eventIdRef.current,
            captureFallback,
          })
            .then((blob) => {
              setPhotos((prev) => [...prev, blob]);
              setError(null);
            })
            .catch((err: unknown) => {
              setError(captureErrorText(err));
            });
        }}
        onRemove={(id) => {
          setPhotos((prev) => prev.filter((p) => p.blobId !== id));
        }}
      />
      {reason?.requiresPhoto && photos.length === 0 && (
        <p className="muted">{vi.exception.photoRequired}</p>
      )}
      {error && <p role="alert">{error}</p>}
      <button type="button" className="btn-danger" disabled={!ready} onClick={() => void submit()}>
        {vi.emergency.submit}
      </button>
      <button type="button" className="btn-secondary" onClick={onClose}>
        {vi.stops.cancel}
      </button>
    </>
  );
}
