import {
  blobsOf,
  type LocalBlob,
  type OutboxEvent,
  readOwner,
  type TmsDriverDb,
} from '../db/driverDb.js';

export type LostPhotoKind = 'PHOTO' | 'DOCUMENT' | 'SIGNATURE' | 'ODOMETER';

export interface LostPhoto {
  blob: LocalBlob;
  event: OutboxEvent;
  kind: LostPhotoKind;
  /** Điểm hoặc chuyến thiếu ảnh; null khi chuyến không còn trên máy. */
  place: string | null;
  tripCode: string;
}

/** Bị cách ly vì mất ảnh, khác với bị máy chủ từ chối: tài xế tự xử lý được. */
export const isPhotoLoss = (event: OutboxEvent): boolean =>
  event.lastError?.startsWith('PHOTO_') ?? false;

const includesKey = (value: unknown, key: string | null) =>
  Array.isArray(value) && value.includes(key);

function kindOf(event: OutboxEvent, key: string | null): LostPhotoKind {
  const { signatureKey, odometerPhotoKey, documentPhotoKeys } = event.payload;
  if (signatureKey === key) {
    return 'SIGNATURE';
  }
  if (odometerPhotoKey === key) {
    return 'ODOMETER';
  }
  return includesKey(documentPhotoKeys, key) ? 'DOCUMENT' : 'PHOTO';
}

/**
 * Ảnh không gửi được, cũ trước. Có `tripId` thì chỉ ảnh của chuyến đó, cộng ảnh bắt đầu chuyến của mọi chuyến: thiếu nó
 * thì máy chủ chưa mở ca, không nhận SOS và vị trí.
 */
export async function findLostPhotos(db: TmsDriverDb, tripId?: string): Promise<LostPhoto[]> {
  const found: LostPhoto[] = [];
  const blobs = await blobsOf(db, await readOwner(db), 'FAILED');
  for (const blob of blobs.sort((a, b) => a.createdAt - b.createdAt)) {
    const event = await db.outbox.get(blob.eventId);
    if (!event || (tripId && event.tripId !== tripId && event.type !== 'TRIP_STARTED')) {
      continue;
    }
    const trip = event.tripId ? await db.trips.get(event.tripId) : undefined;
    const stop = event.stopId ? await db.stops.get(event.stopId) : undefined;
    found.push({
      blob,
      event,
      kind: kindOf(event, blob.s3Key),
      place: stop?.data.addressText ?? trip?.data.code ?? null,
      tripCode: trip?.data.code ?? '',
    });
  }
  return found;
}

/** Gọi trong giao dịch: sự kiện bị cách ly vì ảnh được gửi lại khi không còn ảnh nào hỏng. */
export async function releaseWhenPhotosIntact(db: TmsDriverDb, eventId: string): Promise<void> {
  const event = await db.outbox.get(eventId);
  const stillLost = await db.blobs
    .where('eventId')
    .equals(eventId)
    .filter((b) => b.status === 'FAILED')
    .count();
  if (event?.status === 'QUARANTINED' && isPhotoLoss(event) && stillLost === 0) {
    await db.outbox.update(eventId, { status: 'PENDING', lastError: null, retryCount: 0 });
  }
}

/**
 * Thay ảnh hỏng bằng ảnh mới cho đúng sự kiện cũ: đổi ảnh, mọi trường nhắc tới khoá cũ và trạng thái trong một giao
 * dịch. Sự kiện chưa từng gửi nên nội dung đổi được; `deviceTime` giữ nguyên. Trả false khi ảnh không còn ở trạng thái hỏng.
 */
export async function retakePhoto(
  db: TmsDriverDb,
  lostBlobId: string,
  photo: LocalBlob,
): Promise<boolean> {
  return db.transaction('rw', db.outbox, db.blobs, async () => {
    const old = await db.blobs.get(lostBlobId);
    const event = old && (await db.outbox.get(old.eventId));
    if (old?.status !== 'FAILED' || event?.status !== 'QUARANTINED' || !old.s3Key || !photo.s3Key) {
      return false;
    }
    await db.blobs.delete(old.blobId);
    await db.blobs.add({ ...photo, eventId: event.eventId });
    // Nội dung đổi thì lần báo văn phòng trước không còn đúng: bỏ dấu để báo lại (EP-004-R02)
    const next: OutboxEvent = {
      ...event,
      payload: replaceKey(event.payload, old.s3Key, photo.s3Key, photo.captureFallback ?? false),
    };
    delete next.reportedAt;
    await db.outbox.put(next);
    await releaseWhenPhotosIntact(db, event.eventId);
    return true;
  });
}

function replaceKey(
  payload: Record<string, unknown>,
  oldKey: string,
  newKey: string,
  captureFallback: boolean,
): Record<string, unknown> {
  const next = { ...payload };
  for (const field of ['photoKeys', 'documentPhotoKeys']) {
    const keys = payload[field];
    if (Array.isArray(keys)) {
      next[field] = keys.map((key: unknown) => (key === oldKey ? newKey : key));
    }
  }
  for (const field of ['signatureKey', 'odometerPhotoKey']) {
    if (payload[field] === oldKey) {
      next[field] = newKey;
    }
  }
  const fallback = Array.isArray(payload['captureFallbackKeys'])
    ? payload['captureFallbackKeys'].filter((key: unknown) => key !== oldKey)
    : [];
  if (captureFallback) {
    fallback.push(newKey);
  }
  delete next['captureFallbackKeys'];
  return fallback.length > 0 ? { ...next, captureFallbackKeys: fallback } : next;
}
