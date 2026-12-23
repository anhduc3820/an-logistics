import { ApiError } from '@tms/api-client';
import { type DriverClientLogEntry, type UndeliverableEventPayload } from '../api/driverApi.js';
import { type HandedOverEvent, type OutboxEvent, type TmsDriverDb } from '../db/driverDb.js';
import { DRIVER_APP_VERSION } from '../pwa/deviceIdentity.js';
import { isPhotoLoss } from '../trips/photoRetake.js';

/** Vị trí bị từ chối không bàn giao cho văn phòng: chỉ xoá và đếm (EP-004-V09). */
export const LOCATION_SAMPLES = 'LOCATION_SAMPLES';
/** Lý do của việc máy chủ có trả lời lượt gửi nhưng chưa nhận, bàn giao lúc đăng xuất. */
export const NOT_ACCEPTED = 'NOT_ACCEPTED';

/**
 * Đăng xuất được chưa, sau một lượt gửi:
 * - `READY`: được; `left` việc chưa bàn giao được vẫn nằm trên máy dưới tên tài xế.
 * - `PHOTOS`: có ảnh không gửi được, phải hỏi tài xế có bỏ không.
 * - `WAITING`: mạng, máy chủ hoặc kho ảnh lỗi tạm thời.
 * - `BLOCKED`: máy chủ cũ, chưa nhận bàn giao.
 * - `STOPPED`: đã hết phiên hoặc phải cập nhật ứng dụng.
 */
export type LogoutCheck =
  | { state: 'READY'; left: number; sos: boolean }
  | { state: 'PHOTOS'; count: number }
  | { state: 'WAITING' | 'BLOCKED' | 'STOPPED' };

/** Vì sao máy chủ không nhận: lý do máy chủ trả, hoặc mã lỗi đã ghi trên sự kiện. */
export const reasonOfEvent = (ev: OutboxEvent): string =>
  ev.reasonCode ?? ev.lastError ?? NOT_ACCEPTED;

/** Lý do từ lỗi của yêu cầu: chỉ mã HTTP, không có nội dung sự kiện. */
export const reasonOfError = (err: unknown): string =>
  err instanceof ApiError ? `HTTP_${String(err.status)}` : 'NO_RESULT';

export function toUndeliverable(ev: OutboxEvent, reasonCode: string): UndeliverableEventPayload {
  // Không gửi `location`: văn phòng không cần, máy chủ cũng không lưu (Đ-62)
  return {
    eventId: ev.eventId,
    type: ev.type,
    ...(ev.tripId ? { tripId: ev.tripId } : {}),
    ...(ev.stopId ? { stopId: ev.stopId } : {}),
    ...(ev.stopTaskId ? { stopTaskId: ev.stopTaskId } : {}),
    deviceTime: ev.deviceTime,
    appVersion: ev.appVersion,
    reasonCode,
    payload: ev.payload,
  };
}

/**
 * Văn phòng đã giữ sự kiện. Mất ảnh mà ảnh còn chụp lại được thì chỉ đánh dấu; còn lại xoá khỏi máy cùng ảnh, và ghi vào
 * `handedOver` để việc đã làm không hiện lại như chưa làm. Sự kiện vừa đổi trạng thái hoặc nội dung (vừa chụp lại ảnh)
 * thì để yên: văn phòng chưa giữ nội dung mới.
 */
export async function settleHandedOver(
  db: TmsDriverDb,
  events: readonly OutboxEvent[],
  giveUpPhotos: boolean,
  now: number,
): Promise<void> {
  await db.transaction('rw', db.outbox, db.blobs, db.handedOver, async () => {
    for (const ev of events) {
      const current = await db.outbox.get(ev.eventId);
      if (!current || current.status !== ev.status || !samePayload(current, ev)) {
        continue;
      }
      if (current.status === 'QUARANTINED' && isPhotoLoss(current) && !giveUpPhotos) {
        await db.outbox.update(ev.eventId, { reportedAt: now });
        continue;
      }
      await db.outbox.delete(ev.eventId);
      await db.blobs.where('eventId').equals(ev.eventId).delete();
      const entry = handedOverEntry(current);
      if (entry) {
        await db.handedOver.put(entry);
      }
    }
  });
}

const samePayload = (a: OutboxEvent, b: OutboxEvent): boolean =>
  JSON.stringify(a.payload) === JSON.stringify(b.payload);

/** Sự kiện bị từ chối vốn không có kết quả trên máy; sự kiện không thuộc chuyến nào thì không có gì để hiện. */
function handedOverEntry(ev: OutboxEvent): HandedOverEvent | null {
  if (ev.status === 'REJECTED' || ev.tripId === null || ev.ownerUserId === null) {
    return null;
  }
  const { eventId, ownerUserId, type, tripId, stopId, stopTaskId, deviceTime, payload } = ev;
  return {
    eventId,
    ownerUserId,
    type,
    tripId,
    stopId,
    stopTaskId,
    deviceTime,
    payload,
    createdAt: ev.createdAt,
  };
}

/** Xoá các mẫu vị trí không được nhận; trả về dòng log chỉ có số lượng và lý do, không có toạ độ (BR-28). */
export async function dropLocationSamples(
  db: TmsDriverDb,
  events: readonly { ev: OutboxEvent; reason: string }[],
): Promise<DriverClientLogEntry[]> {
  const counts = new Map<string, number>();
  for (const { ev, reason } of events) {
    const { samples } = ev.payload;
    counts.set(reason, (counts.get(reason) ?? 0) + (Array.isArray(samples) ? samples.length : 0));
  }
  await db.outbox.bulkDelete(events.map(({ ev }) => ev.eventId));
  return [...counts].map(([reason, count]) => ({
    level: 'WARN',
    code: 'DRIVER_LOCATION_SAMPLES_DROPPED',
    message: `${String(count)} location samples dropped (${reason})`,
    occurredAt: new Date().toISOString(),
    appVersion: DRIVER_APP_VERSION,
  }));
}
