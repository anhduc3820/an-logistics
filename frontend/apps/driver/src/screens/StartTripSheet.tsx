import { useRef, useState } from 'react';
import { type DriverEventLocationInput } from '../api/driverApi.js';
import { type LocalBlob, type LocalTrip, type TmsDriverDb } from '../db/driverDb.js';
import { newEventId, startTrip } from '../trips/stopActions.js';
import { vi } from '../vi.js';
import { buildChecked, captureErrorText, PhotoList, stampFor } from './ProofParts.js';

interface StartTripSheetProps {
  db: TmsDriverDb;
  trip: LocalTrip;
  captureLocation: () => Promise<DriverEventLocationInput | null>;
  onQueued: () => void;
  onClose: () => void;
}

/** BR-14: bắt đầu chuyến cần km đầu và ảnh đồng hồ. */
export function StartTripSheet({
  db,
  trip,
  captureLocation,
  onQueued,
  onClose,
}: StartTripSheetProps) {
  const eventIdRef = useRef(newEventId());
  const [odometer, setOdometer] = useState('');
  const [photo, setPhoto] = useState<LocalBlob | null>(null);
  const [busy, setBusy] = useState(false);
  const [location, setLocation] = useState<DriverEventLocationInput | null>(null);

  const km = odometer.trim() === '' ? Number.NaN : Number(odometer.replace(',', '.'));
  const ready = Number.isFinite(km) && km >= 0 && photo !== null && !busy;

  const [error, setError] = useState<string | null>(null);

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
    if (!photo) {
      return;
    }
    setBusy(true);
    try {
      await startTrip(
        db,
        trip.id,
        eventIdRef.current,
        { odometerKm: km, odometerPhoto: photo },
        location,
      );
      onQueued();
      onClose();
    } finally {
      setBusy(false);
    }
  };

  return (
    <section className="card" aria-label={vi.start.title}>
      <h2>{vi.start.title}</h2>
      <div className="field">
        <label htmlFor="start-odometer">{vi.start.odometer}</label>
        <input
          id="start-odometer"
          inputMode="decimal"
          value={odometer}
          onChange={(e) => {
            setOdometer(e.target.value);
          }}
        />
      </div>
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
      {!ready && <p className="muted">{vi.start.required}</p>}
      <button type="button" className="btn-primary" disabled={!ready} onClick={() => void submit()}>
        {vi.start.submit}
      </button>
      <button type="button" className="btn-secondary" onClick={onClose}>
        {vi.stops.cancel}
      </button>
    </section>
  );
}
