import { useState } from 'react';
import { type DriverEventLocationInput } from '../api/driverApi.js';
import { type ActionLocation, type LocalTrip, type TmsDriverDb } from '../db/driverDb.js';
import { recordWithLocation } from '../location/recordWithLocation.js';
import { acceptTrip, acknowledgeChange, rejectTrip } from '../trips/tripActions.js';
import { vi } from '../vi.js';

export interface RejectReason {
  code: string;
  label: string;
  requiresNote: boolean;
  requiresPhoto?: boolean;
}

export interface TripActionProps {
  rejectReasons: RejectReason[];
  /** Lý do nhóm SKIP cho bỏ qua / đổi thứ tự điểm (BR-11). */
  skipReasons?: RejectReason[];
  captureLocation: () => Promise<DriverEventLocationInput | null>;
  /** Gọi sau khi một thao tác đã vào hàng chờ, để thử gửi ngay. */
  onQueued: () => void;
  /** Đã ghi từ chối chuyến: rời trang chi tiết, vì chuyến sẽ bị gỡ khỏi máy. */
  onRejected?: (() => void) | undefined;
}

interface TripActionsProps extends TripActionProps {
  db: TmsDriverDb;
  trip: LocalTrip;
}

export function TripActions({
  db,
  trip,
  rejectReasons,
  captureLocation,
  onQueued,
  onRejected,
}: TripActionsProps) {
  const [busy, setBusy] = useState(false);
  const [rejecting, setRejecting] = useState(false);
  const [reasonCode, setReasonCode] = useState('');
  const [note, setNote] = useState('');

  const reason = rejectReasons.find((r) => r.code === reasonCode);
  const canReject = Boolean(reason) && !(reason?.requiresNote && !note.trim());
  const changed = trip.data.waybillVersion > trip.ackedWaybillVersion;

  const run = async (record: (location: ActionLocation) => Promise<void>): Promise<void> => {
    setBusy(true);
    try {
      await recordWithLocation({ db, captureLocation, record, onReady: onQueued });
    } finally {
      setBusy(false);
    }
  };

  if (trip.rejected) {
    return <div className="info-box">{vi.actions.rejected}</div>;
  }

  return (
    <>
      {changed && (
        <section className="card" role="alert">
          <p>{vi.actions.changed}</p>
          <button
            type="button"
            className="btn-primary"
            disabled={busy}
            onClick={() =>
              void run((location) =>
                acknowledgeChange(db, trip.id, trip.data.waybillVersion, location),
              )
            }
          >
            {vi.actions.acknowledge}
          </button>
        </section>
      )}

      {trip.status === 'DISPATCHED' && !rejecting && (
        <section className="action-bar">
          <button
            type="button"
            className="btn-primary"
            disabled={busy}
            onClick={() => void run((location) => acceptTrip(db, trip.id, location))}
          >
            {vi.actions.accept}
          </button>
          <button
            type="button"
            className="btn-danger"
            disabled={busy}
            onClick={() => {
              setRejecting(true);
            }}
          >
            {vi.actions.reject}
          </button>
        </section>
      )}

      {trip.status === 'DISPATCHED' && rejecting && (
        <section className="card">
          <div className="field">
            <label htmlFor="reject-reason">{vi.actions.reason}</label>
            <select
              id="reject-reason"
              value={reasonCode}
              onChange={(e) => {
                setReasonCode(e.target.value);
              }}
            >
              <option value="">{vi.actions.chooseReason}</option>
              {rejectReasons.map((r) => (
                <option key={r.code} value={r.code}>
                  {r.label}
                </option>
              ))}
            </select>
          </div>
          <div className="field">
            <label htmlFor="reject-note">{vi.actions.note}</label>
            <input
              id="reject-note"
              value={note}
              onChange={(e) => {
                setNote(e.target.value);
              }}
            />
          </div>
          <button
            type="button"
            className="btn-danger"
            disabled={busy || !canReject}
            onClick={() =>
              void run((location) => rejectTrip(db, trip.id, reasonCode, note, location)).then(
                onRejected,
              )
            }
          >
            {vi.actions.confirmReject}
          </button>
          <button
            type="button"
            className="btn-secondary"
            disabled={busy}
            onClick={() => {
              setRejecting(false);
            }}
          >
            {vi.actions.cancel}
          </button>
        </section>
      )}
    </>
  );
}
