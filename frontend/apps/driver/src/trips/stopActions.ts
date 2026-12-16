import { v7 as uuidv7 } from 'uuid';
import {
  type DriverEventLocationInput,
  type DriverTripStop,
  type DriverTripTask,
} from '../api/driverApi.js';
import { type LocalBlob, recordDriverAction, type TmsDriverDb } from '../db/driverDb.js';
import { type EffectEvent, applyLocalEffect } from './localEffects.js';

type Location = DriverEventLocationInput | null;

/** DRV-03: mở dẫn đường bằng Google Maps tới toạ độ của điểm dừng. */
export function directionsUrl(lat: number, lon: number): string {
  return `https://www.google.com/maps/dir/?api=1&destination=${String(lat)},${String(lon)}&travelmode=driving`;
}

export type StopStep = 'ARRIVE' | 'START_WORK' | 'COMPLETE' | 'DEPART' | 'NONE';

const BEFORE_ARRIVAL = new Set(['PENDING', 'EN_ROUTE', 'SKIPPED']);
const FINISHED_STOP = new Set(['DONE', 'DONE_WITH_ISSUES', 'FAILED']);

/** Nút lớn kế tiếp của một điểm theo thứ tự mốc ARRIVED → WORK_STARTED → TASK_COMPLETED → DEPARTED (BR-11). */
export function nextStopStep(stop: {
  status: string;
  data: Pick<DriverTripStop, 'departedAt'>;
}): StopStep {
  if (BEFORE_ARRIVAL.has(stop.status)) {
    return 'ARRIVE';
  }
  if (stop.status === 'ARRIVED') {
    return 'START_WORK';
  }
  if (stop.status === 'IN_SERVICE') {
    return 'COMPLETE';
  }
  if (FINISHED_STOP.has(stop.status) && !stop.data.departedAt) {
    return 'DEPART';
  }
  return 'NONE';
}

export interface TaskProofDraft {
  recipientName: string;
  photoCount: number;
  hasSignature: boolean;
  documentPhotoCount: number;
  /** BR-33: số pallet giao và vỏ thu về (số nguyên ≥ 0); `null` khi chưa nhập. */
  palletsDelivered?: number | null | undefined;
  palletsReturned?: number | null | undefined;
}

export type MissingProof = 'PHOTOS' | 'SIGNATURE' | 'DOCUMENT_PHOTO' | 'RECIPIENT_NAME' | 'PALLETS';

/** Đọc ô nhập số pallet: chỉ nhận số nguyên không âm (BR-33); ô trống hoặc sai trả `null`. */
export function parsePalletCount(text: string): number | null {
  const trimmed = text.trim();
  return /^\d{1,6}$/.test(trimmed) ? Number(trimmed) : null;
}

/** Phần payload của số pallet; chỉ gửi khi đã nhập (trường cộng thêm, Đ-50). */
export function palletPayload(
  delivered: number | null | undefined,
  returned: number | null | undefined,
): Record<string, number> {
  return {
    ...(delivered === null || delivered === undefined ? {} : { palletsDelivered: delivered }),
    ...(returned === null || returned === undefined ? {} : { palletsReturned: returned }),
  };
}

/** BR-12: bằng chứng còn thiếu so với yêu cầu đã chép vào việc lúc gửi chuyến (cùng quy tắc ở máy chủ). */
export function missingProofs(task: DriverTripTask, draft: TaskProofDraft): MissingProof[] {
  const missing: MissingProof[] = [];
  if (draft.photoCount < task.requiredPhotos) {
    missing.push('PHOTOS');
  }
  if (task.signatureRequired && !draft.hasSignature) {
    missing.push('SIGNATURE');
  }
  if (task.documentPhotoRequired && draft.documentPhotoCount < 1) {
    missing.push('DOCUMENT_PHOTO');
  }
  if (task.recipientNameRequired && draft.recipientName.trim().length === 0) {
    missing.push('RECIPIENT_NAME');
  }
  if (
    task.palletReturnRequired &&
    (draft.palletsDelivered === null ||
      draft.palletsDelivered === undefined ||
      draft.palletsReturned === null ||
      draft.palletsReturned === undefined)
  ) {
    missing.push('PALLETS');
  }
  return missing;
}

async function record(
  db: TmsDriverDb,
  input: {
    eventId?: string;
    type: string;
    tripId: string;
    stopId?: string;
    stopTaskId?: string;
    location: Location;
    payload?: Record<string, unknown>;
    blobs?: LocalBlob[];
  },
): Promise<void> {
  const payload = input.payload ?? {};
  const deviceTime = new Date().toISOString();
  await recordDriverAction(
    db,
    {
      ...(input.eventId ? { eventId: input.eventId } : {}),
      type: input.type,
      tripId: input.tripId,
      stopId: input.stopId ?? null,
      stopTaskId: input.stopTaskId ?? null,
      deviceTime,
      location: input.location,
      payload,
      ...(input.blobs ? { blobs: input.blobs } : {}),
    },
    async () => {
      const effect: EffectEvent = {
        type: input.type,
        tripId: input.tripId,
        stopId: input.stopId ?? null,
        stopTaskId: input.stopTaskId ?? null,
        deviceTime,
        payload,
      };
      await applyLocalEffect(db, effect);
    },
  );
}

export interface StartTripInput {
  odometerKm: number;
  /** Ảnh đồng hồ công-tơ-mét, dựng bằng `buildLocalBlob` với đúng `eventId` truyền vào. */
  odometerPhoto: LocalBlob;
}

/** BR-14: bắt đầu chuyến cần km đầu và ảnh đồng hồ; mở ca ở máy chủ (BR-27). */
export async function startTrip(
  db: TmsDriverDb,
  tripId: string,
  eventId: string,
  input: StartTripInput,
  location: Location,
): Promise<void> {
  if (!Number.isFinite(input.odometerKm) || input.odometerKm < 0 || !input.odometerPhoto.s3Key) {
    throw new Error('ODOMETER_REQUIRED');
  }
  const photo = input.odometerPhoto;
  await record(db, {
    eventId,
    type: 'TRIP_STARTED',
    tripId,
    location,
    payload: {
      odometerKm: input.odometerKm,
      odometerPhotoKey: photo.s3Key,
      ...(photo.captureFallback ? { captureFallbackKeys: [photo.s3Key] } : {}),
    },
    blobs: [photo],
  });
}

export const newEventId = (): string => uuidv7();

export async function arriveStop(
  db: TmsDriverDb,
  tripId: string,
  stopId: string,
  location: Location,
): Promise<void> {
  await record(db, { type: 'STOP_ARRIVED', tripId, stopId, location });
}

export async function startStopWork(
  db: TmsDriverDb,
  tripId: string,
  stopId: string,
  handledBy: 'DRIVER' | 'WAREHOUSE' | 'HIRED',
  location: Location,
): Promise<void> {
  await record(db, {
    type: 'STOP_WORK_STARTED',
    tripId,
    stopId,
    location,
    payload: { handledBy },
  });
}

export async function departStop(
  db: TmsDriverDb,
  tripId: string,
  stopId: string,
  location: Location,
): Promise<void> {
  await record(db, { type: 'STOP_DEPARTED', tripId, stopId, location });
}

export async function skipStop(
  db: TmsDriverDb,
  tripId: string,
  stopId: string,
  reasonCode: string,
  note: string,
  location: Location,
): Promise<void> {
  const trimmed = note.trim();
  await record(db, {
    type: 'STOP_SKIPPED',
    tripId,
    stopId,
    location,
    payload: trimmed ? { reasonCode, note: trimmed } : { reasonCode },
  });
}

export async function reorderStops(
  db: TmsDriverDb,
  tripId: string,
  stopIds: string[],
  reasonCode: string,
  note: string,
  location: Location,
): Promise<void> {
  const trimmed = note.trim();
  await record(db, {
    type: 'STOPS_REORDERED',
    tripId,
    location,
    payload: trimmed ? { stopIds, reasonCode, note: trimmed } : { stopIds, reasonCode },
  });
}

export interface CompleteTaskInput {
  eventId: string;
  recipientName: string;
  photos: LocalBlob[];
  signature: LocalBlob | null;
  documentPhotos: LocalBlob[];
  paperworkCollected: boolean;
  palletsDelivered?: number | null | undefined;
  palletsReturned?: number | null | undefined;
}

/** BR-12: chỉ ghi TASK_COMPLETED khi đủ bằng chứng; ảnh và chữ ký vào `blobs` cùng giao dịch với sự kiện. */
export async function completeTask(
  db: TmsDriverDb,
  tripId: string,
  stopId: string,
  task: DriverTripTask,
  input: CompleteTaskInput,
  location: Location,
): Promise<void> {
  const missing = missingProofs(task, {
    recipientName: input.recipientName,
    photoCount: input.photos.length,
    hasSignature: input.signature !== null,
    documentPhotoCount: input.documentPhotos.length,
    palletsDelivered: input.palletsDelivered,
    palletsReturned: input.palletsReturned,
  });
  if (missing.length > 0) {
    throw new Error('PROOF_REQUIRED');
  }
  const blobs = [
    ...input.photos,
    ...(input.signature ? [input.signature] : []),
    ...input.documentPhotos,
  ];
  const keys = (list: LocalBlob[]) =>
    list.map((b) => b.s3Key).filter((k): k is string => k !== null);
  const fallbackKeys = keys(blobs.filter((b) => b.captureFallback));
  const recipientName = input.recipientName.trim();
  await record(db, {
    eventId: input.eventId,
    type: 'TASK_COMPLETED',
    tripId,
    stopId,
    stopTaskId: task.id,
    location,
    payload: {
      ...(recipientName ? { recipientName } : {}),
      photoKeys: keys(input.photos),
      ...(input.signature?.s3Key ? { signatureKey: input.signature.s3Key } : {}),
      documentPhotoKeys: keys(input.documentPhotos),
      paperworkCollected: input.paperworkCollected,
      ...palletPayload(input.palletsDelivered, input.palletsReturned),
      ...(fallbackKeys.length > 0 ? { captureFallbackKeys: fallbackKeys } : {}),
    },
    blobs,
  });
}

/**
 * Điểm đang làm: điểm đầu tiên còn mốc phải ghi. Điểm đã bỏ qua chỉ quay lại khi không còn điểm nào
 * khác (Đ-29).
 */
export function activeStop<T extends Parameters<typeof nextStopStep>[0]>(
  stops: readonly T[],
): T | undefined {
  return (
    stops.find((s) => s.status !== 'SKIPPED' && nextStopStep(s) !== 'NONE') ??
    stops.find((s) => nextStopStep(s) !== 'NONE')
  );
}
