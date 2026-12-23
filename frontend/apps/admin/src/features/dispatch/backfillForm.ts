import type { components } from '@tms/api-client';
import { fromVietnamInput, toVietnamInput } from '@tms/domain';
import { v7 as uuidv7 } from 'uuid';
import type { TripDetail } from './tripEdit';

/** Thao tác điện thoại không gửi được, văn phòng nhập thay (Đ-62). */
export type UndeliveredEvent = components['schemas']['UndeliveredEventView'];

export interface TaskEntry {
  readonly at: string;
  /** `ISSUE` chỉ có khi nhập thay một thao tác báo ngoại lệ; nội dung ngoại lệ lấy nguyên từ thao tác đó. */
  readonly result: 'DONE' | 'FAILED' | 'ISSUE';
  readonly recipientName: string;
  readonly paperworkCollected: boolean;
  /** BR-33: số pallet giao và vỏ thu về; chỉ cần với khách bật thu hồi vỏ, máy chủ kiểm. */
  readonly palletsDelivered?: string;
  readonly palletsReturned?: string;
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

/** Chỉ nhận số nguyên không âm (BR-33); ô trống hoặc sai thì không gửi trường đó. */
function palletField(key: 'palletsDelivered' | 'palletsReturned', text: string | undefined) {
  const trimmed = (text ?? '').trim();
  return /^\d{1,6}$/.test(trimmed) ? { [key]: Number(trimmed) } : {};
}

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

const TASK_TYPES = ['TASK_COMPLETED', 'TASK_FAILED', 'TASK_ISSUE_REPORTED'];

const keyOf = (type: string, stopId?: string, stopTaskId?: string) =>
  `${type}:${stopId ?? ''}:${stopTaskId ?? ''}`;

/**
 * Mỗi ô nhập giữ một {@code eventId}: gửi lại không ghi trùng mốc đã nhận (BR-15). Thao tác {@code original} của tài xế
 * giữ mã gốc, kể cả khi văn phòng đổi kết quả của việc.
 */
export function stableIds(original?: UndeliveredEvent): (key: string) => string {
  const ids = new Map<string, string>();
  if (original?.id && original.type) {
    const types = TASK_TYPES.includes(original.type) ? TASK_TYPES : [original.type];
    for (const type of types) {
      ids.set(keyOf(type, original.stopId, original.stopTaskId), original.id);
    }
  }
  return (key) => {
    const id = ids.get(key) ?? uuidv7();
    ids.set(key, id);
    return id;
  };
}

/** Trường của từng loại thao tác mà biểu mẫu cho sửa; các trường khác giữ như tài xế đã gửi. */
const EDITABLE: Readonly<Record<string, readonly string[]>> = {
  TRIP_STARTED: ['odometerKm'],
  TRIP_COMPLETED: ['odometerKm'],
  STOP_SKIPPED: ['reasonCode'],
  STOP_WORK_STARTED: ['handledBy'],
  TASK_COMPLETED: ['recipientName', 'paperworkCollected', 'palletsDelivered', 'palletsReturned'],
  TASK_FAILED: ['recipientName', 'reasonCode', 'failureParty'],
  TASK_ISSUE_REPORTED: ['recipientName'],
};

function withOriginal(event: BackfillEvent, original: UndeliveredEvent | undefined): BackfillEvent {
  if (!original || event.eventId !== original.id || event.type !== original.type) {
    return event;
  }
  const editable = EDITABLE[event.type] ?? [];
  const kept = Object.entries(original.payload ?? {}).filter(([key]) => !editable.includes(key));
  return { ...event, payload: { ...Object.fromEntries(kept), ...event.payload } };
}

/** Ô giờ chỉ tới phút: không sửa thì giữ nguyên giờ bấm của tài xế tới giây. */
function originalTime(original: UndeliveredEvent | undefined, eventId: string, at: string) {
  const time = original?.id === eventId ? original.deviceTime : undefined;
  return time && toVietnamInput(time) === at ? time : fromVietnamInput(at);
}

const text = (value: unknown): string =>
  typeof value === 'string' || typeof value === 'number' ? String(value) : '';

function oneOf<T extends string>(value: unknown, allowed: readonly T[]): T | undefined {
  return allowed.find((item) => item === value);
}

/** Điền sẵn biểu mẫu từ thao tác của tài xế; các mốc khác để trống. */
export function draftFromEvent(event: UndeliveredEvent): BackfillDraft {
  const at = toVietnamInput(event.deviceTime);
  const payload = event.payload ?? {};
  const stop = (entry: Partial<StopEntry>): BackfillDraft => ({
    ...EMPTY_DRAFT,
    stops: { [event.stopId ?? '']: { ...EMPTY_STOP, ...entry } },
  });
  const task = (entry: Partial<TaskEntry>): BackfillDraft => ({
    ...EMPTY_DRAFT,
    tasks: {
      [event.stopTaskId ?? '']: {
        ...EMPTY_TASK,
        at,
        recipientName: text(payload['recipientName']),
        ...entry,
      },
    },
  });
  const reasonCode = text(payload['reasonCode']);
  switch (event.type) {
    case 'TRIP_STARTED':
      return { ...EMPTY_DRAFT, startedAt: at, startKm: text(payload['odometerKm']) };
    case 'TRIP_COMPLETED':
      return { ...EMPTY_DRAFT, completedAt: at, endKm: text(payload['odometerKm']) };
    case 'STOP_ARRIVED':
      return stop({ arrivedAt: at });
    case 'STOP_WORK_STARTED':
      return stop({
        workStartedAt: at,
        handledBy: oneOf(payload['handledBy'], ['DRIVER', 'WAREHOUSE', 'HIRED'] as const) ?? '',
      });
    case 'STOP_DEPARTED':
      return stop({ departedAt: at });
    case 'STOP_SKIPPED':
      return stop({ skippedAt: at, ...(reasonCode ? { skipReasonCode: reasonCode } : {}) });
    case 'TASK_COMPLETED':
      return task({
        paperworkCollected: payload['paperworkCollected'] === true,
        palletsDelivered: text(payload['palletsDelivered']),
        palletsReturned: text(payload['palletsReturned']),
      });
    case 'TASK_FAILED': {
      const party = oneOf(payload['failureParty'], ['CUSTOMER', 'COMPANY', 'OTHER'] as const);
      return task({
        result: 'FAILED',
        ...(reasonCode ? { reasonCode } : {}),
        ...(party ? { failureParty: party } : {}),
      });
    }
    case 'TASK_ISSUE_REPORTED':
      return task({ result: 'ISSUE' });
    default:
      return EMPTY_DRAFT;
  }
}

/** Điểm và việc của thao tác còn trong chuyến; không còn thì biểu mẫu không có chỗ để nhập. */
export function fitsTrip(trip: TripDetail, event: UndeliveredEvent): boolean {
  const type = event.type ?? '';
  if (type.startsWith('TRIP_')) {
    return true;
  }
  const stop = (trip.stops ?? []).find((s) => s.id && s.id === event.stopId);
  if (!stop || !TASK_TYPES.includes(type)) {
    return Boolean(stop);
  }
  return (stop.tasks ?? []).some((t) => t.id && t.id === event.stopTaskId);
}

/** Chỉ các mốc đã nhập giờ mới thành sự kiện; máy chủ xếp theo giờ rồi áp quy tắc (BR-18). */
export function buildEvents(
  trip: TripDetail,
  draft: BackfillDraft,
  idFor: (key: string) => string = stableIds(),
  original?: UndeliveredEvent,
): BackfillEvent[] {
  const events: BackfillEvent[] = [];
  const add = (
    type: string,
    at: string,
    payload: Record<string, unknown> = {},
    stopId?: string,
    stopTaskId?: string,
  ) => {
    if (!at) {
      return;
    }
    const eventId = idFor(keyOf(type, stopId, stopTaskId));
    const deviceTime = originalTime(original, eventId, at);
    if (deviceTime) {
      events.push(
        withOriginal(
          {
            eventId,
            type,
            deviceTime,
            payload,
            ...(stopId ? { stopId } : {}),
            ...(stopTaskId ? { stopTaskId } : {}),
          },
          original,
        ),
      );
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
      const pallets = {
        ...palletField('palletsDelivered', done.palletsDelivered),
        ...palletField('palletsReturned', done.palletsReturned),
      };
      if (done.result === 'FAILED') {
        add(
          'TASK_FAILED',
          done.at,
          { reasonCode: done.reasonCode, failureParty: done.failureParty, ...recipient },
          stopId,
          taskId,
        );
      } else if (done.result === 'ISSUE') {
        add('TASK_ISSUE_REPORTED', done.at, recipient, stopId, taskId);
      } else {
        add('TASK_COMPLETED', done.at, { ...recipient, ...paperwork, ...pallets }, stopId, taskId);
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
          return done?.at && done.result !== 'FAILED';
        });
        const started = entry.workStartedAt && entry.handledBy;
        const half = Boolean(entry.workStartedAt) !== Boolean(entry.handledBy);
        return !stop.handledBy && (half || (hasResult && !started));
      })
      .map((stop) => stop.id ?? ''),
  );
}
