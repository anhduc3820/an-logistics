import { useState } from 'react';
import { type DriverEventLocationInput } from '../api/driverApi.js';
import { type LocalStop, type TmsDriverDb } from '../db/driverDb.js';
import { recordWithLocation } from '../location/recordWithLocation.js';
import { reorderStops } from '../trips/stopActions.js';
import { vi } from '../vi.js';
import { type RejectReason } from './TripActions.js';

interface ReorderStopsSheetProps {
  db: TmsDriverDb;
  tripId: string;
  /** Các điểm chưa bắt đầu làm, theo thứ tự thực tế hiện tại; chỉ các điểm này được đổi vị trí. */
  stops: LocalStop[];
  /** Điểm đã bắt đầu hoặc kết thúc: giữ nguyên vị trí đầu của `stopIds` (Đ-39). */
  lockedIds: string[];
  reasons: RejectReason[];
  captureLocation: () => Promise<DriverEventLocationInput | null>;
  onQueued: () => void;
  onClose: () => void;
}

/** BR-11: đổi thứ tự điểm kèm lý do nhóm SKIP; thứ tự kế hoạch giữ nguyên (Đ-39). */
export function ReorderStopsSheet({
  db,
  tripId,
  stops,
  lockedIds,
  reasons,
  captureLocation,
  onQueued,
  onClose,
}: ReorderStopsSheetProps) {
  const [order, setOrder] = useState(stops);
  const [reasonCode, setReasonCode] = useState('');
  const [note, setNote] = useState('');
  const [busy, setBusy] = useState(false);

  const reason = reasons.find((r) => r.code === reasonCode);
  const ready = Boolean(reason) && !(reason?.requiresNote && !note.trim()) && !busy;

  const move = (index: number, delta: number) => {
    setOrder((prev) => {
      const next = [...prev];
      const target = index + delta;
      if (target < 0 || target >= next.length) {
        return prev;
      }
      const moved = next[index];
      const other = next[target];
      if (!moved || !other) {
        return prev;
      }
      next[index] = other;
      next[target] = moved;
      return next;
    });
  };

  const submit = async () => {
    setBusy(true);
    try {
      const stopIds = [...lockedIds, ...order.map((s) => s.id)];
      await recordWithLocation({
        db,
        captureLocation,
        record: (location) => reorderStops(db, tripId, stopIds, reasonCode, note, location),
        onReady: onQueued,
      });
      onClose();
    } finally {
      setBusy(false);
    }
  };

  return (
    <section className="card" aria-label={vi.stops.reorder}>
      <h2>{vi.stops.reorder}</h2>
      <ol>
        {order.map((stop, index) => (
          <li key={stop.id}>
            <p>{stop.data.addressText}</p>
            <p className="muted">{vi.stops.plannedOrder(stop.seq)}</p>
            <button
              type="button"
              className="btn-compact"
              disabled={index === 0}
              onClick={() => {
                move(index, -1);
              }}
            >
              {vi.stops.moveUp}
            </button>
            <button
              type="button"
              className="btn-compact"
              disabled={index === order.length - 1}
              onClick={() => {
                move(index, 1);
              }}
            >
              {vi.stops.moveDown}
            </button>
          </li>
        ))}
      </ol>
      <div className="field">
        <label htmlFor="reorder-reason">{vi.stops.reorderReason}</label>
        <select
          id="reorder-reason"
          value={reasonCode}
          onChange={(e) => {
            setReasonCode(e.target.value);
          }}
        >
          <option value="">{vi.stops.chooseReason}</option>
          {reasons.map((r) => (
            <option key={r.code} value={r.code}>
              {r.label}
            </option>
          ))}
        </select>
      </div>
      <div className="field">
        <label htmlFor="reorder-note">{vi.stops.note}</label>
        <input
          id="reorder-note"
          value={note}
          onChange={(e) => {
            setNote(e.target.value);
          }}
        />
      </div>
      <button type="button" className="btn-primary" disabled={!ready} onClick={() => void submit()}>
        {vi.stops.confirmReorder}
      </button>
      <button type="button" className="btn-secondary" onClick={onClose}>
        {vi.stops.cancel}
      </button>
    </section>
  );
}
