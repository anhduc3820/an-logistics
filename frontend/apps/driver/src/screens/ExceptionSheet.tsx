import { FAILURE_PARTIES, type FailureParty, ISSUE_TYPES, type IssueType } from '@tms/domain';
import { useState } from 'react';
import { type DriverEventLocationInput, type DriverTripItem } from '../api/driverApi.js';
import {
  type LocalBlob,
  type LocalStop,
  type LocalTask,
  type LocalTrip,
  type TmsDriverDb,
} from '../db/driverDb.js';
import { SignatureCanvas } from '../media/SignatureCanvas.js';
import {
  failTask,
  parseQuantity,
  issueRequirements,
  reportTaskIssue,
} from '../trips/exceptionActions.js';
import { missingProofs, newEventId, parsePalletCount } from '../trips/stopActions.js';
import { vi } from '../vi.js';
import { buildChecked, captureErrorText, PalletFields, PhotoList, stampFor } from './ProofParts.js';
import { ReasonSelect } from './ReasonSelect.js';
import { type RejectReason } from './TripActions.js';

interface ExceptionSheetProps {
  mode: 'issue' | 'fail';
  db: TmsDriverDb;
  trip: LocalTrip;
  stop: LocalStop;
  task: LocalTask;
  reasons: RejectReason[];
  captureLocation: () => Promise<DriverEventLocationInput | null>;
  onQueued: () => void;
  onClose: () => void;
}

/** DRV-06: ghi ngoại lệ tại điểm (BR-13) hoặc giao thất bại (BR-06). */
export function ExceptionSheet({
  mode,
  db,
  trip,
  stop,
  task,
  reasons,
  captureLocation,
  onQueued,
  onClose,
}: ExceptionSheetProps) {
  const [eventId] = useState(newEventId);
  const types: readonly IssueType[] = ISSUE_TYPES[task.data.type ?? 'DELIVERY'];
  const [issueType, setIssueType] = useState<IssueType | ''>('');
  const req = issueRequirements(task.data, issueType);
  const items: DriverTripItem[] = trip.data.orders.find((o) => o.id === req.orderId)?.items ?? [];
  const [party, setParty] = useState<FailureParty | ''>('');
  const [reasonCode, setReasonCode] = useState('');
  const [note, setNote] = useState('');
  const [actual, setActual] = useState<Record<string, string>>({});
  const [photos, setPhotos] = useState<LocalBlob[]>([]);
  const [documents, setDocuments] = useState<LocalBlob[]>([]);
  const [signature, setSignature] = useState<LocalBlob | null>(null);
  const [recipient, setRecipient] = useState('');
  const [paperwork, setPaperwork] = useState(false);
  const [palletsDelivered, setPalletsDelivered] = useState('');
  const [palletsReturned, setPalletsReturned] = useState('');
  const [location, setLocation] = useState<DriverEventLocationInput | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const issue = mode === 'issue';
  const reason = reasons.find((r) => r.code === reasonCode);
  const first = req.status === 'PENDING';
  const missing =
    issue && first
      ? missingProofs(req, {
          recipientName: recipient,
          photoCount: photos.length,
          hasSignature: signature !== null,
          documentPhotoCount: documents.length,
          palletsDelivered: parsePalletCount(palletsDelivered),
          palletsReturned: parsePalletCount(palletsReturned),
        })
      : [];
  const noteMissing = reason?.requiresNote === true && note.trim() === '';
  const badQuantity = items.some((item) => {
    const raw = actual[item.id]?.trim();
    return Boolean(raw) && parseQuantity(raw ?? '') === null;
  });
  const photoMissing = reason?.requiresPhoto === true && photos.length === 0;
  const ready =
    !busy &&
    !badQuantity &&
    !photoMissing &&
    reason !== undefined &&
    !noteMissing &&
    (issue ? issueType !== '' && missing.length === 0 : party !== '' && photos.length > 0);

  const build = async (data: Blob, mimeType: 'image/jpeg' | 'image/png', captured: boolean) => {
    try {
      const blob = await buildChecked(db, {
        data,
        mimeType,
        eventId: eventId,
        captureFallback: captured,
      });
      setError(null);
      return blob;
    } catch (err) {
      setError(captureErrorText(err));
      return null;
    }
  };
  const add = (set: typeof setPhotos) => (data: Blob, captureFallback: boolean) => {
    void build(data, 'image/jpeg', captureFallback).then((blob) => {
      if (blob) {
        set((prev) => [...prev, blob]);
      }
    });
  };
  const remove = (set: typeof setPhotos) => (id: string) => {
    set((prev) => prev.filter((p) => p.blobId !== id));
  };

  const submit = async () => {
    setBusy(true);
    try {
      const target = { tripId: trip.id, stopId: stop.id, task: req };
      if (mode === 'issue' && issueType !== '') {
        const changed = items.flatMap((item) => {
          const value = parseQuantity(actual[item.id] ?? '');
          return value !== null && item.quantity !== null
            ? [{ orderItemId: item.id, expectedQty: item.quantity, actualQty: value }]
            : [];
        });
        await reportTaskIssue(
          db,
          target,
          {
            eventId: eventId,
            issueType,
            reasonCode,
            note,
            items: changed,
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
      } else if (party !== '') {
        await failTask(
          db,
          target,
          { eventId: eventId, reasonCode, failureParty: party, note, photos },
          location,
        );
      }
      onQueued();
      onClose();
    } finally {
      setBusy(false);
    }
  };

  const stamp = stampFor(trip.data.code, captureLocation, setLocation);
  const title = issue ? vi.exception.issueTitle : vi.exception.failTitle;
  return (
    <section className="card" aria-label={title}>
      <h2>{title}</h2>
      {issue ? (
        <div className="field">
          <label htmlFor="issue-type">{vi.exception.issueType}</label>
          <select
            id="issue-type"
            value={issueType}
            onChange={(e) => {
              setIssueType(e.target.value as IssueType | '');
            }}
          >
            <option value="">{vi.exception.choose}</option>
            {types.map((type) => (
              <option key={type} value={type}>
                {vi.exception.types[type]}
              </option>
            ))}
          </select>
        </div>
      ) : (
        <div className="field">
          <label htmlFor="failure-party">{vi.exception.party}</label>
          <select
            id="failure-party"
            value={party}
            onChange={(e) => {
              setParty(e.target.value as FailureParty | '');
            }}
          >
            <option value="">{vi.exception.choose}</option>
            {FAILURE_PARTIES.map((key) => (
              <option key={key} value={key}>
                {vi.exception.parties[key]}
              </option>
            ))}
          </select>
        </div>
      )}
      <ReasonSelect
        id="exception-reason"
        reasons={reasons}
        value={reasonCode}
        onChange={setReasonCode}
      />
      <div className="field">
        <label htmlFor="exception-note">{vi.stops.note}</label>
        <input
          id="exception-note"
          value={note}
          onChange={(e) => {
            setNote(e.target.value);
          }}
        />
      </div>
      {issue &&
        items.map((item) => (
          <div className="field" key={item.id}>
            <label htmlFor={`qty-${item.id}`}>
              {vi.exception.actualQty(item.name, String(item.quantity ?? ''), item.unit ?? '')}
            </label>
            <input
              id={`qty-${item.id}`}
              inputMode="decimal"
              value={actual[item.id] ?? ''}
              onChange={(e) => {
                setActual((prev) => ({ ...prev, [item.id]: e.target.value }));
              }}
            />
          </div>
        ))}
      <PhotoList
        label={vi.exception.photo}
        photos={photos}
        stamp={stamp}
        onCaptured={add(setPhotos)}
        onRemove={remove(setPhotos)}
      />
      {issue && req.documentPhotoRequired && (
        <PhotoList
          label={vi.proof.document}
          photos={documents}
          stamp={stamp}
          onCaptured={add(setDocuments)}
          onRemove={remove(setDocuments)}
        />
      )}
      {issue && req.signatureRequired && (
        <div className="field">
          <p>{vi.proof.signature}</p>
          <SignatureCanvas
            onChange={(png) => {
              if (png) {
                void build(png, 'image/png', false).then(setSignature);
              } else {
                setSignature(null);
              }
            }}
          />
        </div>
      )}
      {issue && req.recipientNameRequired && (
        <div className="field">
          <label htmlFor="exception-recipient">{vi.proof.recipient}</label>
          <input
            id="exception-recipient"
            value={recipient}
            onChange={(e) => {
              setRecipient(e.target.value);
            }}
          />
        </div>
      )}
      {issue && first && req.palletReturnRequired && (
        <PalletFields
          idPrefix="exception"
          delivered={palletsDelivered}
          returned={palletsReturned}
          onDelivered={setPalletsDelivered}
          onReturned={setPalletsReturned}
        />
      )}
      {issue && req.paperworkCollectRequired && (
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
      {badQuantity && <p role="alert">{vi.exception.badQuantity}</p>}
      {photoMissing && <p className="muted">{vi.exception.photoRequired}</p>}
      {error && <p role="alert">{error}</p>}
      {missing.length > 0 && (
        <ul className="muted" aria-label={vi.proof.missingList}>
          {missing.map((m) => (
            <li key={m}>{vi.proof.missing[m]}</li>
          ))}
        </ul>
      )}
      <button type="button" className="btn-danger" disabled={!ready} onClick={() => void submit()}>
        {vi.exception.submit}
      </button>
      <button type="button" className="btn-secondary" onClick={onClose}>
        {vi.stops.cancel}
      </button>
    </section>
  );
}
