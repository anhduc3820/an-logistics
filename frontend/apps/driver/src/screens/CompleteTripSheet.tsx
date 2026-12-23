import { useRef, useState } from 'react';
import { type DriverEventLocationInput } from '../api/driverApi.js';
import {
  type LocalBlob,
  type LocalStop,
  type LocalTrip,
  type TmsDriverDb,
} from '../db/driverDb.js';
import { completeTrip } from '../trips/exceptionActions.js';
import { newEventId } from '../trips/stopActions.js';
import { vi } from '../vi.js';
import { buildChecked, captureErrorText, PhotoList, stampFor } from './ProofParts.js';

interface CompleteTripSheetProps {
  db: TmsDriverDb;
  trip: LocalTrip;
  /** Điểm còn bị bỏ qua; rỗng thì vào thẳng phần nhập km. */
  skipped: readonly LocalStop[];
  captureLocation: () => Promise<DriverEventLocationInput | null>;
  onQueued: () => void;
  onClose: () => void;
}

/** BR-14: kết thúc chuyến cần km cuối và ảnh đồng hồ, hoặc báo đồng hồ hỏng. */
export function CompleteTripSheet({
  db,
  trip,
  skipped,
  captureLocation,
  onQueued,
  onClose,
}: CompleteTripSheetProps) {
  const eventIdRef = useRef(newEventId());
  const [odometer, setOdometer] = useState('');
  const [broken, setBroken] = useState(false);
  const [photo, setPhoto] = useState<LocalBlob | null>(null);
  const [location, setLocation] = useState<DriverEventLocationInput | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [leaveSkipped, setLeaveSkipped] = useState(false);

  // Máy chủ chỉ nhận tối đa một chữ số lẻ
  const km = /^\d+([.,]\d)?$/.test(odometer.trim())
    ? Number(odometer.trim().replace(',', '.'))
    : Number.NaN;
  const start = trip.data.odometerStartKm;
  const belowStart = !broken && Number.isFinite(km) && start != null && km < start;
  const ready = !busy && (broken || (Number.isFinite(km) && !belowStart && photo !== null));

  const onCaptured = async (jpeg: Blob, captureFallback: boolean) => {
    try {
      setPhoto(
        await buildChecked(db, {
          data: jpeg,
          mimeType: 'image/jpeg',
          eventId: eventIdRef.current,
          captureFallback,
        }),
      );
      setError(null);
    } catch (err) {
      setError(captureErrorText(err));
    }
  };

  const submit = async () => {
    setBusy(true);
    try {
      await completeTrip(
        db,
        trip.id,
        { eventId: eventIdRef.current, odometerKm: broken ? null : km, photo },
        location,
      );
      onQueued();
      onClose();
    } finally {
      setBusy(false);
    }
  };

  // Đ-60: tài xế phải thấy còn điểm nào chưa làm trước khi kết thúc
  if (skipped.length > 0 && !leaveSkipped) {
    return (
      <section className="card" aria-label={vi.finish.skippedTitle}>
        <h2>{vi.finish.skippedTitle}</h2>
        <p role="alert">{vi.finish.skippedHint}</p>
        <ul>
          {skipped.map((stop) => (
            <li key={stop.id}>{stop.data.addressText ?? vi.finish.noAddress(stop.seq)}</li>
          ))}
        </ul>
        <button type="button" className="btn-primary" onClick={onClose}>
          {vi.finish.backToStop}
        </button>
        <button
          type="button"
          className="btn-secondary"
          onClick={() => {
            setLeaveSkipped(true);
          }}
        >
          {vi.finish.leaveSkipped}
        </button>
      </section>
    );
  }

  return (
    <section className="card" aria-label={vi.finish.title}>
      <h2>{vi.finish.title}</h2>
      <label className="field">
        <input
          type="checkbox"
          checked={broken}
          onChange={(e) => {
            setBroken(e.target.checked);
          }}
        />{' '}
        {vi.finish.broken}
      </label>
      {!broken && (
        <div className="field">
          <label htmlFor="end-odometer">{vi.finish.odometer}</label>
          <input
            id="end-odometer"
            inputMode="decimal"
            value={odometer}
            onChange={(e) => {
              setOdometer(e.target.value);
            }}
          />
        </div>
      )}
      {belowStart && <p role="alert">{vi.finish.belowStart}</p>}
      <PhotoList
        label={vi.start.odometerPhoto}
        photos={photo ? [photo] : []}
        stamp={stampFor(trip.data.code, captureLocation, setLocation)}
        onCaptured={(jpeg, fb) => void onCaptured(jpeg, fb)}
        onRemove={() => {
          setPhoto(null);
        }}
      />
      {error && <p role="alert">{error}</p>}
      <button type="button" className="btn-primary" disabled={!ready} onClick={() => void submit()}>
        {vi.finish.submit}
      </button>
      <button type="button" className="btn-secondary" onClick={onClose}>
        {vi.stops.cancel}
      </button>
    </section>
  );
}
