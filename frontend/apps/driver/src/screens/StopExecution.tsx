import { useState } from 'react';
import { type DriverEventLocationInput } from '../api/driverApi.js';
import {
  type ActionLocation,
  type LocalStop,
  type LocalTask,
  type LocalTrip,
  type TmsDriverDb,
} from '../db/driverDb.js';
import { recordWithLocation } from '../location/recordWithLocation.js';
import {
  activeStop,
  arriveStop,
  departStop,
  nextStopStep,
  skipStop,
  startStopWork,
} from '../trips/stopActions.js';
import { vi } from '../vi.js';
import { CompleteTripSheet } from './CompleteTripSheet.js';
import { ExceptionSheet } from './ExceptionSheet.js';
import { ReorderStopsSheet } from './ReorderStopsSheet.js';
import { StartTripSheet } from './StartTripSheet.js';
import { TaskProofForm } from './TaskProofForm.js';
import { type RejectReason } from './TripActions.js';
import { Icon } from '../icons.js';

type HandledBy = 'DRIVER' | 'WAREHOUSE' | 'HIRED';
type Sheet =
  | 'none'
  | 'start'
  | 'finish'
  | 'reorder'
  | 'skip'
  | { task: LocalTask; mode: 'complete' | 'issue' | 'fail' };

interface StopExecutionProps {
  db: TmsDriverDb;
  trip: LocalTrip;
  /** Điểm theo thứ tự thực tế. */
  stops: LocalStop[];
  tasks: LocalTask[];
  skipReasons: RejectReason[];
  /** Lý do nhóm ISSUE và FAILED (DRV-06). */
  issueReasons?: RejectReason[];
  failReasons?: RejectReason[];
  captureLocation: () => Promise<DriverEventLocationInput | null>;
  onQueued: () => void;
}

/** Điểm chưa bắt đầu làm: được đổi vị trí. Điểm đã bắt đầu hoặc kết thúc giữ nguyên vị trí đầu (Đ-39). */
const MOVABLE = new Set(['PENDING', 'EN_ROUTE', 'SKIPPED']);
const EXCLUDED = new Set(['CANCELLED', 'TRANSFERRED']);
/** Biểu mẫu mở từ thanh đáy nằm trên đầu trang: kéo vào tầm nhìn. */
const reveal = (element: HTMLElement | null) => {
  // jsdom không có scrollIntoView
  if (element && 'scrollIntoView' in element) element.scrollIntoView({ block: 'start' });
};

/** Nút lớn cuối màn hình theo thứ tự mốc tại điểm, kèm bắt đầu chuyến, bỏ qua và đổi thứ tự (DRV-04, DRV-05). */
export function StopExecution({
  db,
  trip,
  stops,
  tasks,
  skipReasons,
  issueReasons = [],
  failReasons = [],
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
  const run = async (record: (location: ActionLocation) => Promise<void>) => {
    setBusy(true);
    try {
      await recordWithLocation({ db, captureLocation, record, onReady: onQueued });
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
      <div ref={reveal} className="sheet">
        <StartTripSheet
          db={db}
          trip={trip}
          captureLocation={captureLocation}
          onQueued={onQueued}
          onClose={close}
        />
      </div>
    ) : (
      <div className="action-bar">
        <button
          type="button"
          className="btn-primary btn-big"
          onClick={() => {
            setSheet('start');
          }}
        >
          <Icon name="play" />
          {vi.start.open}
        </button>
      </div>
    );
  }

  // Chuyến đã chuyển xe vẫn phải kết thúc phần đã chạy (Đ-04)
  if (trip.status !== 'IN_PROGRESS' && trip.status !== 'TRANSFERRED') {
    return null;
  }

  // Điểm đã bỏ qua chỉ quay lại khi không còn điểm nào khác (Đ-29). Chuyến đã chuyển xe chỉ còn
  // việc kết thúc chuyến (Đ-04)
  const open = trip.status === 'TRANSFERRED' ? [] : stops;
  const active = activeStop(open);
  // Điểm bỏ qua tính là đã kết thúc: được kết thúc chuyến mà không ghé lại
  const canFinish = !active || active.status === 'SKIPPED';
  const movable = stops.filter((s) => MOVABLE.has(s.status));
  const lockedIds = stops
    .filter((s) => !MOVABLE.has(s.status) && !EXCLUDED.has(s.status))
    .map((s) => s.id);
  const reasonOk = skipReasons.find((r) => r.code === skipReason);

  if (sheet === 'reorder') {
    return (
      <div ref={reveal} className="sheet">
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
      </div>
    );
  }

  if (typeof sheet === 'object' && active && sheet.mode !== 'complete') {
    return (
      <div ref={reveal} className="sheet">
        <ExceptionSheet
          mode={sheet.mode}
          db={db}
          trip={trip}
          stop={active}
          task={sheet.task}
          reasons={sheet.mode === 'issue' ? issueReasons : failReasons}
          captureLocation={captureLocation}
          onQueued={onQueued}
          onClose={close}
        />
      </div>
    );
  }

  if (typeof sheet === 'object' && active) {
    return (
      <div ref={reveal} className="sheet">
        <TaskProofForm
          db={db}
          trip={trip}
          stop={active}
          task={sheet.task}
          captureLocation={captureLocation}
          onQueued={onQueued}
          onClose={close}
        />
      </div>
    );
  }

  if (sheet === 'finish') {
    return (
      <div ref={reveal} className="sheet">
        <CompleteTripSheet
          db={db}
          trip={trip}
          skipped={open.filter((s) => s.status === 'SKIPPED')}
          captureLocation={captureLocation}
          onQueued={onQueued}
          onClose={close}
        />
      </div>
    );
  }

  const finishButton = canFinish && (
    <button
      type="button"
      className={active ? 'btn-secondary' : 'btn-primary btn-big'}
      onClick={() => {
        setSheet('finish');
      }}
    >
      <Icon name="check" />
      {vi.finish.open}
    </button>
  );

  if (!active) {
    return <div className="action-bar">{finishButton}</div>;
  }
  const step = nextStopStep(active);
  const atStop = tasks.filter((t) => t.stopId === active.id);
  const pendingTask = atStop.find((t) => t.status === 'PENDING');
  const pendingDelivery = atStop.find((t) => t.status === 'PENDING' && t.data.type === 'DELIVERY');
  // Xe chưa rời điểm thì vẫn ghi thêm được ngoại lệ cho việc đã có ngoại lệ (tab 5, Đ-41)
  const issuedTask =
    step === 'DEPART' ? atStop.find((t) => t.status === 'DONE_WITH_ISSUES') : undefined;

  return (
    <>
      <div className="stop-actions">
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
          <section ref={reveal} className="card" aria-label={vi.stops.skip}>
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
        {step === 'COMPLETE' && pendingTask && (
          <button
            type="button"
            className="btn-secondary"
            onClick={() => {
              setSheet({ task: pendingTask, mode: 'issue' });
            }}
          >
            {vi.exception.openIssue}
          </button>
        )}
        {(step === 'COMPLETE' || step === 'START_WORK') && pendingDelivery && (
          <button
            type="button"
            className="btn-danger"
            onClick={() => {
              setSheet({ task: pendingDelivery, mode: 'fail' });
            }}
          >
            {vi.exception.openFail}
          </button>
        )}
        {issuedTask && (
          <button
            type="button"
            className="btn-secondary"
            onClick={() => {
              setSheet({ task: issuedTask, mode: 'issue' });
            }}
          >
            {vi.exception.more}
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
                setSheet({ task: pendingTask, mode: 'complete' });
              } else if (step === 'DEPART') {
                void run((loc) => departStop(db, trip.id, active.id, loc));
              }
            }}
          >
            {vi.stops.step[step]}
          </button>
        )}
        {finishButton}
      </div>
    </>
  );
}
