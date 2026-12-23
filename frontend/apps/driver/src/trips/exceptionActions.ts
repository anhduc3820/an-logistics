import { type DriverEventLocationInput, type DriverTripTask } from '../api/driverApi.js';
import { type LocalBlob, readOwner, recordDriverAction, type TmsDriverDb } from '../db/driverDb.js';
import { applyLocalEffect } from './localEffects.js';
import { SOS_NOTICE_KEY } from './sosNotice.js';
import { missingProofs, palletPayload } from './stopActions.js';

type Location = DriverEventLocationInput | null;

/** Loại ngoại lệ theo loại điểm (Đ-12, cùng quy tắc ở máy chủ). */
export const ISSUE_TYPES = {
  PICKUP: ['NOT_READY', 'SHORT', 'OVER', 'WRONG_GOODS'],
  DELIVERY: ['SHORT', 'OVER', 'DAMAGED', 'PARTIAL_REJECT'],
} as const;

export type IssueType = (typeof ISSUE_TYPES)[keyof typeof ISSUE_TYPES][number];
/** Đ-63: hàng chưa sẵn sàng là lấy hàng thất bại, không có gì để ký nhận nên chỉ cần ảnh. */
export function issueRequirements(task: DriverTripTask, issueType: string): DriverTripTask {
  return issueType === 'NOT_READY'
    ? {
        ...task,
        signatureRequired: false,
        documentPhotoRequired: false,
        recipientNameRequired: false,
        paperworkCollectRequired: false,
        palletReturnRequired: false,
      }
    : task;
}

export type FailureParty = 'CUSTOMER' | 'COMPANY' | 'OTHER';

export interface IssueItem {
  orderItemId: string;
  expectedQty: number;
  actualQty: number;
}

interface Target {
  tripId: string;
  stopId: string;
  task: DriverTripTask;
}

async function record(
  db: TmsDriverDb,
  input: {
    eventId?: string;
    type: string;
    tripId: string | null;
    stopId?: string;
    stopTaskId?: string;
    location: Location;
    payload: Record<string, unknown>;
    blobs: LocalBlob[];
  },
): Promise<void> {
  const deviceTime = new Date().toISOString();
  const stopId = input.stopId ?? null;
  const stopTaskId = input.stopTaskId ?? null;
  await recordDriverAction(
    db,
    {
      ...(input.eventId ? { eventId: input.eventId } : {}),
      type: input.type,
      tripId: input.tripId,
      stopId,
      stopTaskId,
      deviceTime,
      location: input.location,
      payload: input.payload,
      blobs: input.blobs,
    },
    async () => {
      await applyLocalEffect(db, {
        type: input.type,
        tripId: input.tripId,
        stopId,
        stopTaskId,
        deviceTime,
        payload: input.payload,
      });
    },
  );
}

const keys = (blobs: LocalBlob[]): string[] =>
  blobs.map((b) => b.s3Key).filter((k): k is string => k !== null);

/** Ảnh chụp bằng ứng dụng camera ngoài phải được đánh dấu (Đ-39). */
function fallback(blobs: LocalBlob[]): { captureFallbackKeys?: string[] } {
  const list = keys(blobs.filter((b) => b.captureFallback));
  return list.length > 0 ? { captureFallbackKeys: list } : {};
}

function optional(key: string, value: string): Record<string, string> {
  const trimmed = value.trim();
  return trimmed ? { [key]: trimmed } : {};
}

/** Số lượng viết kiểu Việt Nam ("1.000,5"), tối đa 3 chữ số lẻ; null khi sai dạng. */
export function parseQuantity(raw: string): number | null {
  const text = raw.trim();
  return /^(\d{1,3}(\.\d{3})+|\d+)(,\d{1,3})?$/.test(text)
    ? Number(text.replaceAll('.', '').replace(',', '.'))
    : null;
}

export interface IssueInput {
  eventId: string;
  issueType: IssueType;
  reasonCode: string;
  note: string;
  items: IssueItem[];
  recipientName: string;
  photos: LocalBlob[];
  signature: LocalBlob | null;
  documentPhotos: LocalBlob[];
  paperworkCollected: boolean;
  palletsDelivered?: number | null | undefined;
  palletsReturned?: number | null | undefined;
}

/** BR-13: ghi ngoại lệ đóng việc thành "xong có ngoại lệ", vẫn phải đủ bằng chứng (BR-12, Đ-41). */
export async function reportTaskIssue(
  db: TmsDriverDb,
  target: Target,
  input: IssueInput,
  location: Location,
): Promise<void> {
  // Việc đã đóng với ngoại lệ thì bằng chứng đã nộp ở lần trước (tab 5, Đ-41)
  const missing =
    target.task.status === 'PENDING'
      ? missingProofs(issueRequirements(target.task, input.issueType), {
          recipientName: input.recipientName,
          photoCount: input.photos.length,
          hasSignature: input.signature !== null,
          documentPhotoCount: input.documentPhotos.length,
          palletsDelivered: input.palletsDelivered,
          palletsReturned: input.palletsReturned,
        })
      : [];
  if (missing.length > 0) {
    throw new Error('PROOF_REQUIRED');
  }
  const blobs = [
    ...input.photos,
    ...(input.signature ? [input.signature] : []),
    ...input.documentPhotos,
  ];
  await record(db, {
    eventId: input.eventId,
    type: 'TASK_ISSUE_REPORTED',
    tripId: target.tripId,
    stopId: target.stopId,
    stopTaskId: target.task.id,
    location,
    payload: {
      issueType: input.issueType,
      reasonCode: input.reasonCode,
      ...optional('note', input.note),
      ...(input.items.length > 0 ? { items: input.items } : {}),
      ...optional('recipientName', input.recipientName),
      photoKeys: keys(input.photos),
      ...(input.signature?.s3Key ? { signatureKey: input.signature.s3Key } : {}),
      documentPhotoKeys: keys(input.documentPhotos),
      paperworkCollected: input.paperworkCollected,
      ...palletPayload(input.palletsDelivered, input.palletsReturned),
      ...fallback(blobs),
    },
    blobs,
  });
}

export interface FailureInput {
  eventId: string;
  reasonCode: string;
  failureParty: FailureParty;
  note: string;
  photos: LocalBlob[];
}

/** BR-06: giao thất bại cần lý do và ít nhất một ảnh. */
export async function failTask(
  db: TmsDriverDb,
  target: Target,
  input: FailureInput,
  location: Location,
): Promise<void> {
  if (input.photos.length === 0) {
    throw new Error('PHOTO_REQUIRED');
  }
  await record(db, {
    eventId: input.eventId,
    type: 'TASK_FAILED',
    tripId: target.tripId,
    stopId: target.stopId,
    stopTaskId: target.task.id,
    location,
    payload: {
      reasonCode: input.reasonCode,
      failureParty: input.failureParty,
      ...optional('note', input.note),
      photoKeys: keys(input.photos),
      ...fallback(input.photos),
    },
    blobs: input.photos,
  });
}

export interface CompleteTripInput {
  eventId: string;
  /** `null` khi đồng hồ hỏng (BR-14). */
  odometerKm: number | null;
  photo: LocalBlob | null;
}

export async function completeTrip(
  db: TmsDriverDb,
  tripId: string,
  input: CompleteTripInput,
  location: Location,
): Promise<void> {
  const { odometerKm, photo } = input;
  if (odometerKm !== null && !photo?.s3Key) {
    throw new Error('ODOMETER_REQUIRED');
  }
  const photos = photo ? [photo] : [];
  await record(db, {
    eventId: input.eventId,
    type: 'TRIP_COMPLETED',
    tripId,
    location,
    payload: {
      ...(odometerKm === null ? { odometerBroken: true } : { odometerKm }),
      ...(photo?.s3Key ? { odometerPhotoKey: photo.s3Key } : {}),
      ...fallback(photos),
    },
    blobs: photos,
  });
}

export async function reportIncident(
  db: TmsDriverDb,
  input: { eventId: string; incidentType: string; note: string; photos: LocalBlob[] },
  location: Location,
): Promise<void> {
  await record(db, {
    eventId: input.eventId,
    type: 'INCIDENT_REPORTED',
    tripId: null,
    location,
    payload: {
      incidentType: input.incidentType,
      ...optional('note', input.note),
      photoKeys: keys(input.photos),
      ...fallback(input.photos),
    },
    blobs: input.photos,
  });
}

/** Đ-19: máy chủ lấy chuyến từ chuyến đang chạy của tài xế. */
export async function raiseSos(db: TmsDriverDb, location: Location): Promise<void> {
  await recordDriverAction(db, { type: 'SOS_RAISED', location }, async () => {
    await db.meta.put({ key: SOS_NOTICE_KEY, value: (await readOwner(db)) ?? '' });
  });
}
