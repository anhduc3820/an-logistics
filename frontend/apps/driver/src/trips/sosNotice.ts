import { eventsOf, readOwner, type TmsDriverDb } from '../db/driverDb.js';
import { vi } from '../vi.js';

/**
 * Tài xế nào đã bấm SOS mà chưa bấm "Đã hiểu". Nằm trong `meta` vì màn hình "cần cập nhật" có thể thay trang chủ ngay sau
 * khi gửi, và ứng dụng có thể bị tắt (Đ-19, EP-004-V28).
 */
export const SOS_NOTICE_KEY = 'sosNotice';
/** Số trực lưu riêng, không mất theo phiên: lúc cần gọi có thể không còn phiên nào. */
const SOS_HOTLINE_KEY = 'sosHotline';
/** Quá thời gian này mà chưa ai trả lời thì coi là chưa tới (tab 5 § SOS). */
export const SOS_ANSWER_WAIT_MS = 30_000;

export async function saveSosHotline(db: TmsDriverDb, hotline: string): Promise<void> {
  await db.meta.put({ key: SOS_HOTLINE_KEY, value: hotline });
}

export async function confirmSos(db: TmsDriverDb): Promise<void> {
  await db.meta.delete(SOS_NOTICE_KEY);
}

export interface SosNotice {
  /** Còn SOS trên máy mà cả máy chủ lẫn văn phòng đều chưa nhận. */
  unsent: boolean;
  /** Giờ bấm (đồng hồ máy) của SOS chưa ai nhận lâu nhất. */
  unsentSince: number | null;
  /** Đã gửi ít nhất một lần mà chưa ai nhận: bị từ chối, lỗi mạng hoặc lỗi máy chủ. */
  attempted: boolean;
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
  const unsent = sos.filter((ev) => ev.reportedAt === undefined);
  const raisedBy = (await db.meta.get(SOS_NOTICE_KEY))?.value;
  return {
    unsent: unsent.length > 0,
    unsentSince: unsent.length > 0 ? Math.min(...unsent.map((ev) => ev.createdAt)) : null,
    attempted: unsent.some((ev) => ev.retryCount > 0),
    onPhone: sos.length > 0,
    unconfirmed: owner !== null && raisedBy === owner,
    hotline: (await db.meta.get(SOS_HOTLINE_KEY))?.value ?? '',
  };
}

/** `failed`: không ghi được vào máy; `sent`: đang gửi; `offline`: chưa tới; `received`: máy chủ hoặc văn phòng đã nhận. */
export type SosState = 'failed' | 'sent' | 'offline' | 'received';

/** Chưa khai số trực thì nhắc gọi văn phòng, vì không có nút gọi. */
export function sosText(state: SosState, hotline: string): string {
  return hotline ? vi.emergency[state] : vi.emergency.noHotline[state];
}
