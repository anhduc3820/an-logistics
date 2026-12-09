import { useState } from 'react';
import { type DriverEventLocationInput } from '../api/driverApi.js';
import {
  type LocalStop,
  type LocalTask,
  type LocalTrip,
  type TmsDriverDb,
} from '../db/driverDb.js';
import {
  arriveStop,
  departStop,
  nextStopStep,
  skipStop,
  startStopWork,
} from '../trips/stopActions.js';
import { vi } from '../vi.js';
import { ReorderStopsSheet } from './ReorderStopsSheet.js';
import { StartTripSheet } from './StartTripSheet.js';
import { TaskProofForm } from './TaskProofForm.js';
import { type RejectReason } from './TripActions.js';

type HandledBy = 'DRIVER' | 'WAREHOUSE' | 'HIRED';
type Sheet = 'none' | 'start' | 'reorder' | 'skip' | { task: LocalTask };

interface StopExecutionProps {
  db: TmsDriverDb;
  trip: LocalTrip;
  /** Điểm theo thứ tự thực tế. */
  stops: LocalStop[];
  tasks: LocalTask[];
  skipReasons: RejectReason[];
  captureLocation: () => Promise<DriverEventLocationInput | null>;
  onQueued: () => void;
}

/** Điểm chưa bắt đầu làm: được đổi vị trí. Điểm đã bắt đầu hoặc kết thúc giữ nguyên vị trí đầu (Đ-39). */
const MOVABLE = new Set(['PENDING', 'EN_ROUTE', 'SKIPPED']);
const EXCLUDED = new Set(['CANCELLED', 'TRANSFERRED']);

/** Nút lớn cuối màn hình theo thứ tự mốc tại điểm, kèm bắt đầu chuyến, bỏ qua và đổi thứ tự (DRV-04, DRV-05). */
export function StopExecution({
  db,
  trip,
  stops,
  tasks,
  skipReasons,
  captureLocation,
  onQueued,
}: StopExecutionProps) {
  const [sheet, setSheet] = useState<Sheet>('none');
  const [handledBy, setHandledBy] = useState<HandledBy>('DRIVER');
  const [skipReason, setSkipReason] = useState('');
  const [skipNote, setSkipNote] = useState('');
  const [busy, setBusy] = useState(false);

  const close = () => {
    setSheet('none');
  };
  const run = async (action: (location: DriverEventLocationInput | null) => Promise<void>) => {
    setBusy(true);
    try {
      await action(await captureLocation());
      onQueued();
      close();
    } finally {
      setBusy(false);
    }
  };

  if (trip.rejected) {
    return null;
  }

  if (trip.status === 'ACCEPTED') {
    return sheet === 'start' ? (
      <StartTripSheet
        db={db}
        trip={trip}
        captureLocation={captureLocation}
        onQueued={onQueued}
        onClose={close}
      />
    ) : (
      <div className="action-bar">
        <button
          type="button"
          className="btn-primary btn-big"
          onClick={() => {
            setSheet('start');
          }}
        >
          {vi.start.open}
        </button>
      </div>
    );
  }

  if (trip.status !== 'IN_PROGRESS') {
    return null;
  }

  // Điểm đã bỏ qua chỉ quay lại khi không còn điểm nào khác (Đ-29)
  const active =
    stops.find((s) => s.status !== 'SKIPPED' && nextStopStep(s) !== 'NONE') ??
    stops.find((s) => nextStopStep(s) !== 'NONE');
  const movable = stops.filter((s) => MOVABLE.has(s.status));
  const lockedIds = stops
    .filter((s) => !MOVABLE.has(s.status) && !EXCLUDED.has(s.status))
    .map((s) => s.id);
  const reasonOk = skipReasons.find((r) => r.code === skipReason);

  if (sheet === 'reorder') {
    return (
      <ReorderStopsSheet
        db={db}
        tripId={trip.id}
        stops={movable}
        lockedIds={lockedIds}
        reasons={skipReasons}
        captureLocation={captureLocation}
        onQueued={onQueued}
        onClose={close}
      />
    );
  }

  if (typeof sheet === 'object' && active) {
    return (
      <TaskProofForm
        db={db}
        trip={trip}
        stop={active}
        task={sheet.task}
        captureLocation={captureLocation}
        onQueued={onQueued}
        onClose={close}
      />
    );
  }

  if (!active) {
    return null;
  }
  const step = nextStopStep(active);
  const pendingTask = tasks.find((t) => t.stopId === active.id && t.status === 'PENDING');

  return (
    <>
      {movable.length > 1 && (
        <button
          type="button"
          className="btn-secondary"
          onClick={() => {
            setSheet('reorder');
          }}
        >
          {vi.stops.reorder}
        </button>
      )}
      {sheet === 'skip' && (
        <section className="card" aria-label={vi.stops.skip}>
          <div className="field">
            <label htmlFor="skip-reason">{vi.stops.skipReason}</label>
            <select
              id="skip-reason"
              value={skipReason}
              onChange={(e) => {
                setSkipReason(e.target.value);
              }}
            >
              <option value="">{vi.stops.chooseReason}</option>
              {skipReasons.map((r) => (
                <option key={r.code} value={r.code}>
                  {r.label}
                </option>
              ))}
            </select>
          </div>
          <div className="field">
            <label htmlFor="skip-note">{vi.stops.note}</label>
            <input
              id="skip-note"
              value={skipNote}
              onChange={(e) => {
                setSkipNote(e.target.value);
              }}
            />
          </div>
          <button
            type="button"
            className="btn-danger"
            disabled={busy || !reasonOk || (reasonOk.requiresNote && !skipNote.trim())}
            onClick={() =>
              void run((loc) => skipStop(db, trip.id, active.id, skipReason, skipNote, loc))
            }
          >
            {vi.stops.confirmSkip}
          </button>
          <button type="button" className="btn-secondary" onClick={close}>
            {vi.stops.cancel}
          </button>
        </section>
      )}
      <div className="action-bar">
        <p className="muted">
          {vi.stops.nextStop}: {active.data.addressText}
        </p>
        {step === 'START_WORK' && (
          <div className="field">
            <label htmlFor="handled-by">{vi.stops.handledBy}</label>
            <select
              id="handled-by"
              value={handledBy}
              onChange={(e) => {
                setHandledBy(e.target.value as HandledBy);
              }}
            >
              {(Object.keys(vi.stops.handledByOptions) as HandledBy[]).map((key) => (
                <option key={key} value={key}>
                  {vi.stops.handledByOptions[key]}
                </option>
              ))}
            </select>
          </div>
        )}
        {step !== 'NONE' && (
          <button
            type="button"
            className="btn-primary btn-big"
            disabled={busy || (step === 'COMPLETE' && !pendingTask)}
            onClick={() => {
              if (step === 'ARRIVE') {
                void run((loc) => arriveStop(db, trip.id, active.id, loc));
              } else if (step === 'START_WORK') {
                void run((loc) => startStopWork(db, trip.id, active.id, handledBy, loc));
              } else if (step === 'COMPLETE' && pendingTask) {
                setSheet({ task: pendingTask });
              } else if (step === 'DEPART') {
                void run((loc) => departStop(db, trip.id, active.id, loc));
              }
            }}
          >
            {vi.stops.step[step]}
          </button>
        )}
        {step === 'ARRIVE' && (
          <button
            type="button"
            className="btn-danger"
            onClick={() => {
              setSheet('skip');
            }}
          >
            {vi.stops.skip}
          </button>
        )}
      </div>
    </>
  );
}
