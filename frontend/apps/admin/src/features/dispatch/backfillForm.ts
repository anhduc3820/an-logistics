import { fromVietnamInput } from '@tms/domain';
import { v7 as uuidv7 } from 'uuid';
import type { TripDetail } from './tripEdit';

export interface TaskEntry {
  readonly at: string;
  readonly result: 'DONE' | 'FAILED';
  readonly recipientName: string;
  readonly paperworkCollected: boolean;
  readonly reasonCode?: string;
  readonly failureParty?: 'CUSTOMER' | 'COMPANY' | 'OTHER';
}

export interface StopEntry {
  readonly arrivedAt: string;
  readonly workStartedAt: string;
  readonly departedAt: string;
  readonly handledBy: '' | 'DRIVER' | 'WAREHOUSE' | 'HIRED';
  readonly skippedAt: string;
  readonly skipReasonCode?: string;
}

export interface BackfillDraft {
  readonly startedAt: string;
  readonly startKm: string;
  readonly completedAt: string;
  readonly endKm: string;
  readonly stops: Readonly<Record<string, StopEntry>>;
  readonly tasks: Readonly<Record<string, TaskEntry>>;
}

export const EMPTY_STOP: StopEntry = {
  arrivedAt: '',
  workStartedAt: '',
  departedAt: '',
  handledBy: '',
  skippedAt: '',
};

export const EMPTY_TASK: TaskEntry = {
  at: '',
  result: 'DONE',
  recipientName: '',
  paperworkCollected: false,
};

export const EMPTY_DRAFT: BackfillDraft = {
  startedAt: '',
  startKm: '',
  completedAt: '',
  endKm: '',
  stops: {},
  tasks: {},
};

export interface BackfillEvent {
  eventId: string;
  type: string;
  stopId?: string;
  stopTaskId?: string;
  deviceTime: string;
  payload: Record<string, unknown>;
}

const km = (value: string) => (value.trim() ? { odometerKm: value.trim().replace(',', '.') } : {});

/** Mỗi ô nhập giữ một {@code eventId}: gửi lại không ghi trùng mốc đã nhận (BR-15). */
export function stableIds(): (key: string) => string {
  const ids = new Map<string, string>();
  return (key) => {
    const id = ids.get(key) ?? uuidv7();
    ids.set(key, id);
    return id;
  };
}

/** Chỉ các mốc đã nhập giờ mới thành sự kiện; máy chủ xếp theo giờ rồi áp quy tắc (BR-18). */
export function buildEvents(
  trip: TripDetail,
  draft: BackfillDraft,
  idFor: (key: string) => string = stableIds(),
): BackfillEvent[] {
  const events: BackfillEvent[] = [];
  const add = (
    type: string,
    at: string,
    payload: Record<string, unknown> = {},
    stopId?: string,
    stopTaskId?: string,
  ) => {
    const deviceTime = at ? fromVietnamInput(at) : null;
    if (deviceTime) {
      events.push({
        eventId: idFor(`${type}:${stopId ?? ''}:${stopTaskId ?? ''}`),
        type,
        deviceTime,
        payload,
        ...(stopId ? { stopId } : {}),
        ...(stopTaskId ? { stopTaskId } : {}),
      });
    }
  };
  add('TRIP_STARTED', draft.startedAt, km(draft.startKm));
  for (const stop of trip.stops ?? []) {
    const stopId = stop.id ?? '';
    const entry = draft.stops[stopId] ?? EMPTY_STOP;
    add('STOP_SKIPPED', entry.skippedAt, { reasonCode: entry.skipReasonCode }, stopId);
    add('STOP_ARRIVED', entry.arrivedAt, {}, stopId);
    add(
      'STOP_WORK_STARTED',
      entry.workStartedAt,
      entry.handledBy ? { handledBy: entry.handledBy } : {},
      stopId,
    );
    for (const task of stop.tasks ?? []) {
      const taskId = task.id ?? '';
      const done = draft.tasks[taskId] ?? EMPTY_TASK;
      const recipient = done.recipientName.trim()
        ? { recipientName: done.recipientName.trim() }
        : {};
      const paperwork = { paperworkCollected: done.paperworkCollected };
      if (done.result === 'FAILED') {
        add(
          'TASK_FAILED',
          done.at,
          { reasonCode: done.reasonCode, failureParty: done.failureParty, ...recipient },
          stopId,
          taskId,
        );
      } else {
        add('TASK_COMPLETED', done.at, { ...recipient, ...paperwork }, stopId, taskId);
      }
    }
    add('STOP_DEPARTED', entry.departedAt, {}, stopId);
  }
  add('TRIP_COMPLETED', draft.completedAt, km(draft.endKm));
  return events;
}

/**
 * Đ-48: điểm có việc đã nhập kết quả phải ghi người bốc xếp, không mặc định hộ. Trả về mã các điểm còn thiếu giờ bắt
 * đầu làm hàng hoặc người bốc xếp.
 */
export function stopsMissingHandledBy(trip: TripDetail, draft: BackfillDraft): Set<string> {
  return new Set(
    (trip.stops ?? [])
      .filter((stop) => {
        const entry = draft.stops[stop.id ?? ''] ?? EMPTY_STOP;
        const hasResult = (stop.tasks ?? []).some((task) => {
          const done = draft.tasks[task.id ?? ''];
          return done?.at && done.result === 'DONE';
        });
        const started = entry.workStartedAt && entry.handledBy;
        const half = Boolean(entry.workStartedAt) !== Boolean(entry.handledBy);
        return !stop.handledBy && (half || (hasResult && !started));
      })
      .map((stop) => stop.id ?? ''),
  );
}
