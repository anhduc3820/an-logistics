import { useEffect, useRef, useState } from 'react';
import { type DriverEventLocationInput } from '../api/driverApi.js';
import { type LocalBlob, type TmsDriverDb } from '../db/driverDb.js';
import { raiseSos, reportIncident } from '../trips/exceptionActions.js';
import { useInShift } from '../trips/useInShift.js';
import { newEventId } from '../trips/stopActions.js';
import { vi } from '../vi.js';
import { buildChecked, captureErrorText, PhotoList, stampFor } from './ProofParts.js';
import { ReasonSelect } from './ReasonSelect.js';
import { type RejectReason } from './TripActions.js';

/** Giữ nút đủ lâu mới gửi SOS, tránh bấm nhầm (tab 5). */
export const SOS_HOLD_MS = 2000;
const SOS_LOCATION_WAIT_MS = 500;

interface EmergencyBarProps {
  db: TmsDriverDb;
  /** Ca đang mở theo lần tải gần nhất; chuyến đang chạy trên máy cũng tính là trong ca (BR-27). */
  hasOpenShift: boolean;
  hotline: string;
  isOnline: boolean;
  reasons: RejectReason[];
  captureLocation: () => Promise<DriverEventLocationInput | null>;
  onQueued: () => void;
}

/** DRV-08: báo sự cố và SOS, luôn kèm nút gọi số trực (Đ-19). */
export function EmergencyBar({
  db,
  hasOpenShift,
  hotline,
  isOnline,
  reasons,
  captureLocation,
  onQueued,
}: EmergencyBarProps) {
  const inShift = useInShift(db, hasOpenShift);
  const [sent, setSent] = useState<'no' | 'queued' | 'failed'>('no');
  const [reporting, setReporting] = useState(false);
  const timerRef = useRef<ReturnType<typeof setTimeout>>(undefined);

  const cancel = () => {
    clearTimeout(timerRef.current);
  };
  useEffect(() => cancel, []);

  if (!inShift) {
    return null;
  }

  const send = async () => {
    // Không chờ định vị (tab 5): quá hạn ngắn thì gửi không kèm toạ độ
    const location = await Promise.race([
      captureLocation().catch(() => null),
      new Promise<null>((resolve) => setTimeout(resolve, SOS_LOCATION_WAIT_MS, null)),
    ]);
    try {
      await raiseSos(db, location);
      setSent('queued');
      onQueued();
    } catch {
      setSent('failed');
    }
  };
  const hold = () => {
    cancel();
    timerRef.current = setTimeout(() => void send(), SOS_HOLD_MS);
  };

  return (
    <>
      <div className="sos-bar">
        <button
          type="button"
          className="btn-danger"
          onPointerDown={hold}
          onPointerUp={cancel}
          onPointerLeave={cancel}
          onPointerCancel={cancel}
          onContextMenu={(e) => {
            e.preventDefault();
          }}
        >
          {vi.emergency.sos}
        </button>
        {sent !== 'no' && (
          <p role="alert">
            {sent === 'failed'
              ? vi.emergency.failed
              : isOnline
                ? vi.emergency.sent
                : vi.emergency.offline}
          </p>
        )}
        {sent !== 'no' && hotline && (
          <a className="btn-primary" href={`tel:${hotline}`}>
            {vi.emergency.call}
          </a>
        )}
      </div>
      <section className="card" aria-label={vi.emergency.title}>
        {reporting ? (
          <IncidentForm
            db={db}
            reasons={reasons}
            captureLocation={captureLocation}
            onQueued={onQueued}
            onClose={() => {
              setReporting(false);
            }}
          />
        ) : (
          <button
            type="button"
            className="btn-secondary"
            onClick={() => {
              setReporting(true);
            }}
          >
            {vi.emergency.report}
          </button>
        )}
      </section>
    </>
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
      await reportIncident(
        db,
        { eventId: eventIdRef.current, incidentType: type, note, photos },
        // không chụp ảnh thì chưa lấy toạ độ lần nào
        location ?? (await captureLocation().catch(() => null)),
      );
      onQueued();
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
