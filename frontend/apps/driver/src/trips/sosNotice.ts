import { eventsOf, readOwner, type TmsDriverDb } from '../db/driverDb.js';

/**
 * Tài xế nào đã bấm SOS mà chưa bấm "Đã hiểu". Nằm trong `meta` vì màn hình "cần cập nhật" có thể thay trang chủ ngay sau
 * khi gửi, và ứng dụng có thể bị tắt (Đ-19, EP-004-V28).
 */
export const SOS_NOTICE_KEY = 'sosNotice';
/** Số trực lưu riêng, không mất theo phiên: lúc cần gọi có thể không còn phiên nào. */
const SOS_HOTLINE_KEY = 'sosHotline';

export async function saveSosHotline(db: TmsDriverDb, hotline: string): Promise<void> {
  await db.meta.put({ key: SOS_HOTLINE_KEY, value: hotline });
}

export async function confirmSos(db: TmsDriverDb): Promise<void> {
  await db.meta.delete(SOS_NOTICE_KEY);
}

export interface SosNotice {
  /** Còn SOS trên máy mà cả máy chủ lẫn văn phòng đều chưa nhận. */
  unsent: boolean;
  /** Còn SOS trên máy. */
  onPhone: boolean;
  /** Tài xế đã bấm SOS và chưa bấm "Đã hiểu". */
  unconfirmed: boolean;
  hotline: string;
}

/** SOS của người đang dùng máy; của người khác thì không nhắc. */
export async function readSosNotice(db: TmsDriverDb): Promise<SosNotice> {
  const owner = await readOwner(db);
  const sos = (await eventsOf(db, owner)).filter((ev) => ev.type === 'SOS_RAISED');
  const raisedBy = (await db.meta.get(SOS_NOTICE_KEY))?.value;
  return {
    unsent: sos.some((ev) => ev.reportedAt === undefined),
    onPhone: sos.length > 0,
    unconfirmed: owner !== null && raisedBy === owner,
    hotline: (await db.meta.get(SOS_HOTLINE_KEY))?.value ?? '',
  };
}
