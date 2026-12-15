import { useRef, useState } from 'react';
import { type DriverEventLocationInput } from '../api/driverApi.js';
import {
  type LocalBlob,
  type LocalStop,
  type LocalTask,
  type LocalTrip,
  type TmsDriverDb,
} from '../db/driverDb.js';
import { SignatureCanvas } from '../media/SignatureCanvas.js';
import { completeTask, missingProofs, newEventId, parsePalletCount } from '../trips/stopActions.js';
import { vi } from '../vi.js';
import { buildChecked, captureErrorText, PalletFields, PhotoList, stampFor } from './ProofParts.js';

interface TaskProofFormProps {
  db: TmsDriverDb;
  trip: LocalTrip;
  stop: LocalStop;
  task: LocalTask;
  captureLocation: () => Promise<DriverEventLocationInput | null>;
  onQueued: () => void;
  onClose: () => void;
}

/** BR-12: chỉ cho hoàn thành khi đủ bằng chứng theo yêu cầu đã chép vào việc. */
export function TaskProofForm({
  db,
  trip,
  stop,
  task,
  captureLocation,
  onQueued,
  onClose,
}: TaskProofFormProps) {
  const eventIdRef = useRef(newEventId());
  const [photos, setPhotos] = useState<LocalBlob[]>([]);
  const [documents, setDocuments] = useState<LocalBlob[]>([]);
  const [signature, setSignature] = useState<LocalBlob | null>(null);
  const [recipient, setRecipient] = useState('');
  const [paperwork, setPaperwork] = useState(false);
  const [palletsDelivered, setPalletsDelivered] = useState('');
  const [palletsReturned, setPalletsReturned] = useState('');
  const [location, setLocation] = useState<DriverEventLocationInput | null>(null);
  const [busy, setBusy] = useState(false);

  const req = task.data;
  const missing = missingProofs(req, {
    recipientName: recipient,
    photoCount: photos.length,
    hasSignature: signature !== null,
    documentPhotoCount: documents.length,
    palletsDelivered: parsePalletCount(palletsDelivered),
    palletsReturned: parsePalletCount(palletsReturned),
  });

  const [error, setError] = useState<string | null>(null);

  const capture =
    (add: (blob: LocalBlob) => void) => async (data: Blob, captureFallback: boolean) => {
      try {
        add(
          await buildChecked(db, {
            data,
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

  const onSignature = async (png: Blob | null) => {
    if (!png) {
      setSignature(null);
      return;
    }
    try {
      setSignature(
        await buildChecked(db, { data: png, mimeType: 'image/png', eventId: eventIdRef.current }),
      );
      setError(null);
    } catch (err) {
      setSignature(null);
      setError(captureErrorText(err));
    }
  };

  const submit = async () => {
    setBusy(true);
    try {
      await completeTask(
        db,
        trip.id,
        stop.id,
        req,
        {
          eventId: eventIdRef.current,
          recipientName: recipient,
          photos,
          signature,
          documentPhotos: documents,
          paperworkCollected: paperwork,
          palletsDelivered: parsePalletCount(palletsDelivered),
          palletsReturned: parsePalletCount(palletsReturned),
        },
        location,
      );
      onQueued();
      onClose();
    } finally {
      setBusy(false);
    }
  };

  const stamp = stampFor(trip.data.code, captureLocation, setLocation);
  return (
    <section className="card" aria-label={vi.proof.title}>
      <h2>{vi.proof.title}</h2>
      {req.requiredPhotos > 0 && (
        <PhotoList
          label={vi.proof.photos(photos.length, req.requiredPhotos)}
          photos={photos}
          stamp={stamp}
          onCaptured={(jpeg, fb) =>
            void capture((b) => {
              setPhotos((prev) => [...prev, b]);
            })(jpeg, fb)
          }
          onRemove={(id) => {
            setPhotos((prev) => prev.filter((p) => p.blobId !== id));
          }}
        />
      )}
      {req.documentPhotoRequired && (
        <PhotoList
          label={vi.proof.document}
          photos={documents}
          stamp={stamp}
          onCaptured={(jpeg, fb) =>
            void capture((b) => {
              setDocuments((prev) => [...prev, b]);
            })(jpeg, fb)
          }
          onRemove={(id) => {
            setDocuments((prev) => prev.filter((p) => p.blobId !== id));
          }}
        />
      )}
      {req.signatureRequired && (
        <div className="field">
          <p>{vi.proof.signature}</p>
          <SignatureCanvas onChange={(png) => void onSignature(png)} />
        </div>
      )}
      {req.recipientNameRequired && (
        <div className="field">
          <label htmlFor="proof-recipient">{vi.proof.recipient}</label>
          <input
            id="proof-recipient"
            value={recipient}
            onChange={(e) => {
              setRecipient(e.target.value);
            }}
          />
        </div>
      )}
      {req.palletReturnRequired && (
        <PalletFields
          idPrefix="proof"
          delivered={palletsDelivered}
          returned={palletsReturned}
          onDelivered={setPalletsDelivered}
          onReturned={setPalletsReturned}
        />
      )}
      {req.paperworkCollectRequired && (
        <label className="field">
          <input
            type="checkbox"
            checked={paperwork}
            onChange={(e) => {
              setPaperwork(e.target.checked);
            }}
          />{' '}
          {vi.proof.paperwork}
        </label>
      )}
      {error && <p role="alert">{error}</p>}
      {missing.length > 0 && (
        <ul className="muted" aria-label={vi.proof.missingList}>
          {missing.map((m) => (
            <li key={m}>{vi.proof.missing[m]}</li>
          ))}
        </ul>
      )}
      <button
        type="button"
        className="btn-primary"
        disabled={busy || missing.length > 0}
        onClick={() => void submit()}
      >
        {vi.proof.submit}
      </button>
      <button type="button" className="btn-secondary" onClick={onClose}>
        {vi.stops.cancel}
      </button>
    </section>
  );
}
