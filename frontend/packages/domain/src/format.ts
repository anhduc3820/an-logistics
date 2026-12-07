import dayjs from 'dayjs';
import timezone from 'dayjs/plugin/timezone.js';
import utc from 'dayjs/plugin/utc.js';

dayjs.extend(utc);
dayjs.extend(timezone);

export const BUSINESS_TIMEZONE = 'Asia/Ho_Chi_Minh';

/** Định dạng ngày giờ theo giờ Việt Nam: dd/MM/yyyy HH:mm (tab 9 § Quy ước giao diện). */
export function formatDateTime(value: string | Date | null | undefined): string {
  if (!value) {
    return '—';
  }
  const d = dayjs(value);
  if (!d.isValid()) {
    return '—';
  }
  return d.tz(BUSINESS_TIMEZONE).format('DD/MM/YYYY HH:mm');
}

/** Định dạng ngày theo giờ Việt Nam: dd/MM/yyyy. */
export function formatDate(value: string | Date | null | undefined): string {
  if (!value) {
    return '—';
  }
  // Với chuỗi YYYY-MM-DD thuần, tránh lệch múi giờ khi parse UTC
  if (typeof value === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(value)) {
    const [y, m, day] = value.split('-');
    return `${day ?? ''}/${m ?? ''}/${y ?? ''}`;
  }
  const d = dayjs(value);
  if (!d.isValid()) {
    return '—';
  }
  return d.tz(BUSINESS_TIMEZONE).format('DD/MM/YYYY');
}

/** Giá trị cho ô `datetime-local` theo giờ Việt Nam; rỗng nếu không có. */
export function toVietnamInput(value: string | null | undefined): string {
  return value ? dayjs(value).tz(BUSINESS_TIMEZONE).format('YYYY-MM-DDTHH:mm') : '';
}

/** Đọc ô `datetime-local` như giờ Việt Nam, trả ISO UTC; `null` nếu để trống. */
export function fromVietnamInput(value: string): string | null {
  return value ? dayjs.tz(value, BUSINESS_TIMEZONE).toISOString() : null;
}

/** Số ngày còn lại tính từ hôm nay (giờ Việt Nam) tới ngày {@code dateYmd} (âm nếu đã quá hạn). */
export function daysUntilDate(dateYmd: string): number {
  const today = dayjs().tz(BUSINESS_TIMEZONE).startOf('day');
  const target = dayjs.tz(dateYmd, BUSINESS_TIMEZONE).startOf('day');
  return target.diff(today, 'day');
}

/** Định dạng số theo chuẩn Việt Nam (vd. 8.450,5). */
export function formatNumber(value: number | null | undefined, maximumFractionDigits = 2): string {
  if (value === null || value === undefined || Number.isNaN(value)) {
    return '—';
  }
  return new Intl.NumberFormat('vi-VN', { maximumFractionDigits }).format(value);
}

export function formatWeightKg(value: number | null | undefined): string {
  if (value === null || value === undefined || Number.isNaN(value)) {
    return '—';
  }
  return `${formatNumber(value, 2)} kg`;
}

export function formatVolumeM3(value: number | null | undefined): string {
  if (value === null || value === undefined || Number.isNaN(value)) {
    return '—';
  }
  return `${formatNumber(value, 3)} m³`;
}

export type SettlementPeriodType = 'WEEK' | 'SEMI_MONTH' | 'MONTH';

export interface PeriodWindow {
  readonly from: string; // YYYY-MM-DD
  readonly to: string; // YYYY-MM-DD
}

/** Tính kỳ bảng kê chứa ngày {@code dateYmd} (khớp PeriodCalculator phía máy chủ, BR-23). */
export function periodContaining(
  periodType: SettlementPeriodType,
  anchorDay: number,
  dateYmd: string,
): PeriodWindow {
  const d = dayjs.tz(dateYmd, BUSINESS_TIMEZONE).startOf('day');
  if (periodType === 'WEEK') {
    const isoDow = d.day() === 0 ? 7 : d.day(); // 1=T2..7=CN
    const normalizedAnchor = Math.min(Math.max(anchorDay, 1), 7);
    const diff = (isoDow - normalizedAnchor + 7) % 7;
    const start = d.subtract(diff, 'day');
    const end = start.add(6, 'day');
    return { from: start.format('YYYY-MM-DD'), to: end.format('YYYY-MM-DD') };
  }
  if (periodType === 'SEMI_MONTH') {
    if (d.date() <= 15) {
      return {
        from: d.date(1).format('YYYY-MM-DD'),
        to: d.date(15).format('YYYY-MM-DD'),
      };
    }
    return {
      from: d.date(16).format('YYYY-MM-DD'),
      to: d.endOf('month').format('YYYY-MM-DD'),
    };
  }
  // MONTH với ngày cắt 1..28
  const anchor = Math.min(Math.max(anchorDay, 1), 28);
  const start = d.date() >= anchor ? d.date(anchor) : d.subtract(1, 'month').date(anchor);
  const nextStart = start.add(1, 'month').date(anchor);
  const end = nextStart.subtract(1, 'day');
  return { from: start.format('YYYY-MM-DD'), to: end.format('YYYY-MM-DD') };
}

/** Xem trước {@code count} kỳ bảng kê kế tiếp cho biểu mẫu hợp đồng (MDM-05, P06-T05). */
export function previewNextPeriods(
  periodType: SettlementPeriodType,
  anchorDay: number,
  fromDateYmd: string,
  count = 3,
): PeriodWindow[] {
  const result: PeriodWindow[] = [];
  let cursor = fromDateYmd;
  for (let i = 0; i < count; i += 1) {
    const win = periodContaining(periodType, anchorDay, cursor);
    result.push(win);
    cursor = dayjs.tz(win.to, BUSINESS_TIMEZONE).add(1, 'day').format('YYYY-MM-DD');
  }
  return result;
}
