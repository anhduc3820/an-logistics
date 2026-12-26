import { v7 as uuidv7 } from 'uuid';
import { type DriverEventLocationInput } from '../api/driverApi.js';
import { attachLocation, type AwaitingLocation, type TmsDriverDb } from '../db/driverDb.js';

export interface RecordWithLocationOptions {
  db: TmsDriverDb;
  captureLocation: () => Promise<DriverEventLocationInput | null>;
  /** Ghi sự kiện, dùng đúng `location` được truyền vào. */
  record: (location: AwaitingLocation) => Promise<unknown>;
  /** Sự kiện đã sẵn sàng gửi: có toạ độ, hoặc biết chắc không có. */
  onReady: () => void;
  eventId?: string;
}

/**
 * Ghi thao tác vào máy ngay khi bấm, toạ độ gắn sau (Đ-76). Trả về khi sự kiện đã nằm trong máy; đóng ứng dụng lúc còn
 * chờ GPS thì thao tác vẫn còn và được gửi không kèm toạ độ. `located` xong khi toạ độ đã gắn hoặc không lấy được.
 */
export async function recordWithLocation({
  db,
  captureLocation,
  record,
  onReady,
  eventId = uuidv7(),
}: RecordWithLocationOptions): Promise<{ located: Promise<void> }> {
  const captured = captureLocation().catch(() => null);
  await record({ awaitingLocation: true, eventId });
  const located = captured
    .then((location) => attachLocation(db, eventId, location))
    // Không gắn được thì sự kiện tự gửi khi hết thời gian chờ
    .catch(() => undefined)
    .then(onReady);
  return { located };
}
