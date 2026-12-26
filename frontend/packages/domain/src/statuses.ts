export interface StatusMeta {
  readonly label: string;
  readonly color: string;
}

export const TRIP_STATUS = {
  DRAFT: { label: 'Nháp', color: 'default' },
  DISPATCHED: { label: 'Đã gửi tài xế', color: 'processing' },
  ACCEPTED: { label: 'Tài xế đã nhận', color: 'cyan' },
  IN_PROGRESS: { label: 'Đang chạy', color: 'blue' },
  TRANSFERRED: { label: 'Đã chuyển xe', color: 'purple' },
  COMPLETED: { label: 'Hoàn thành', color: 'success' },
  CANCELLED: { label: 'Đã huỷ', color: 'error' },
} as const satisfies Record<string, StatusMeta>;

export type TripStatus = keyof typeof TRIP_STATUS;

export const STOP_STATUS = {
  PENDING: { label: 'Chờ thực hiện', color: 'default' },
  EN_ROUTE: { label: 'Đang tới điểm', color: 'processing' },
  ARRIVED: { label: 'Đã tới điểm', color: 'cyan' },
  IN_SERVICE: { label: 'Đang làm hàng', color: 'blue' },
  DONE: { label: 'Hoàn tất', color: 'success' },
  DONE_WITH_ISSUES: { label: 'Xong có ngoại lệ', color: 'warning' },
  FAILED: { label: 'Thất bại', color: 'error' },
  SKIPPED: { label: 'Bỏ qua', color: 'default' },
  CANCELLED: { label: 'Đã huỷ', color: 'error' },
  TRANSFERRED: { label: 'Đã chuyển xe', color: 'purple' },
} as const satisfies Record<string, StatusMeta>;

export type StopStatus = keyof typeof STOP_STATUS;

export const STOP_TASK_STATUS = {
  PENDING: { label: 'Chờ làm', color: 'default' },
  DONE: { label: 'Hoàn tất', color: 'success' },
  DONE_WITH_ISSUES: { label: 'Xong có ngoại lệ', color: 'warning' },
  FAILED: { label: 'Thất bại', color: 'error' },
  CANCELLED: { label: 'Đã huỷ', color: 'error' },
  TRANSFERRED: { label: 'Đã chuyển xe', color: 'purple' },
} as const satisfies Record<string, StatusMeta>;

export type StopTaskStatus = keyof typeof STOP_TASK_STATUS;

export const ORDER_STATUS = {
  UNASSIGNED: { label: 'Chưa xếp chuyến', color: 'default' },
  RESCHEDULED: { label: 'Hẹn giao lại', color: 'gold' },
  ASSIGNED: { label: 'Đã xếp chuyến', color: 'cyan' },
  PICKING_UP: { label: 'Đang lấy hàng', color: 'processing' },
  IN_TRANSIT: { label: 'Đang vận chuyển', color: 'blue' },
  PARTIALLY_DONE: { label: 'Hoàn thành một phần', color: 'lime' },
  FAILED: { label: 'Giao thất bại', color: 'error' },
  DONE_WITH_ISSUES: { label: 'Xong có ngoại lệ', color: 'warning' },
  DONE: { label: 'Hoàn thành', color: 'success' },
  CANCELLED: { label: 'Đã huỷ', color: 'error' },
} as const satisfies Record<string, StatusMeta>;

export type OrderStatus = keyof typeof ORDER_STATUS;

export const ORDER_POINT_STATUS = {
  UNPLANNED: { label: 'Chưa xếp chuyến', color: 'default' },
  PLANNED: { label: 'Đã xếp chuyến', color: 'cyan' },
  IN_PROGRESS: { label: 'Đang thực hiện', color: 'blue' },
  DONE: { label: 'Hoàn tất', color: 'success' },
  DONE_WITH_ISSUES: { label: 'Xong có ngoại lệ', color: 'warning' },
  FAILED: { label: 'Thất bại', color: 'error' },
  CANCELLED: { label: 'Đã huỷ', color: 'error' },
} as const satisfies Record<string, StatusMeta>;

export type OrderPointStatus = keyof typeof ORDER_POINT_STATUS;

export const PAPERWORK_STATUS = {
  NOT_REQUIRED: { label: 'Không yêu cầu', color: 'default' },
  NOT_COLLECTED: { label: 'Chưa thu', color: 'warning' },
  COLLECTED_BY_DRIVER: { label: 'Tài xế đã thu', color: 'processing' },
  RECEIVED_BY_OFFICE: { label: 'Văn phòng đã nhận', color: 'cyan' },
  RETURNED_TO_CUSTOMER: { label: 'Đã trả khách', color: 'success' },
} as const satisfies Record<string, StatusMeta>;

export type PaperworkStatus = keyof typeof PAPERWORK_STATUS;

export const WORK_ITEM_STATUS = {
  OPEN: { label: 'Chưa xử lý', color: 'error' },
  IN_PROGRESS: { label: 'Đang xử lý', color: 'processing' },
  CLOSED: { label: 'Đã đóng', color: 'success' },
} as const satisfies Record<string, StatusMeta>;

export type WorkItemStatus = keyof typeof WORK_ITEM_STATUS;

export const VEHICLE_AVAILABILITY = {
  AVAILABLE: { label: 'Sẵn sàng', color: 'success' },
  MAINTENANCE: { label: 'Đang bảo dưỡng', color: 'warning' },
  SUSPENDED: { label: 'Tạm ngưng', color: 'error' },
} as const satisfies Record<string, StatusMeta>;

export type VehicleAvailability = keyof typeof VEHICLE_AVAILABILITY;

export const DRIVER_STATUS = {
  ACTIVE: { label: 'Đang làm việc', color: 'success' },
  SUSPENDED: { label: 'Tạm ngưng', color: 'error' },
} as const satisfies Record<string, StatusMeta>;

export type DriverStatus = keyof typeof DRIVER_STATUS;

export function getStatusMeta(
  map: Readonly<Record<string, StatusMeta>>,
  code: string | null | undefined,
): StatusMeta {
  if (!code) {
    return { label: '—', color: 'default' };
  }
  return map[code] ?? { label: code, color: 'default' };
}

/** Lý do loại và cảnh báo khi gán xe, tài xế (tab 4 § Mã lý do khi gán; BR-07, BR-08, BR-09). */
export const ASSIGNMENT_REASON = {
  OVER_CAPACITY: 'Quá tải trọng',
  OVER_VOLUME: 'Quá thể tích',
  BODY_TYPE_MISMATCH: 'Sai kiểu thùng',
  DOCUMENT_EXPIRED: 'Giấy tờ xe thiếu hoặc hết hạn',
  VEHICLE_UNAVAILABLE: 'Xe đang bảo dưỡng hoặc tạm ngưng',
  LICENSE_EXPIRED: 'GPLX thiếu hoặc hết hạn',
  LICENSE_CLASS_MISMATCH: 'Hạng GPLX không phù hợp',
  MISSING_VEHICLE_WEIGHT: 'Xe thiếu số liệu khối lượng',
  DRIVER_SUSPENDED: 'Tài xế đang tạm ngưng',
  SCHEDULE_OVERLAP: 'Trùng lịch với chuyến khác',
  NO_SHARE_CUSTOMER: 'Khách hàng không cho ghép chung',
  MAX_CUSTOMERS_PER_TRIP: 'Số khách trên chuyến vượt mức cho phép',
  OVER_PALLET_CAPACITY: 'Vượt sức chứa pallet',
  DRIVER_ON_LEAVE: 'Tài xế đang nghỉ',
  CARGO_ON_BOARD: 'Còn hàng trên xe',
} as const satisfies Record<string, string>;

export function assignmentReasonLabel(code: string): string {
  return (ASSIGNMENT_REASON as Readonly<Record<string, string>>)[code] ?? code;
}

export const WORK_ITEM_SEVERITY = {
  CRITICAL: { label: 'Khẩn cấp', color: 'magenta' },
  HIGH: { label: 'Cao', color: 'error' },
  NORMAL: { label: 'Thường', color: 'processing' },
  LOW: { label: 'Thấp', color: 'default' },
} as const satisfies Record<string, StatusMeta>;

export const SETTLEMENT_PERIOD_STATUS = {
  OPEN: { label: 'Đang mở', color: 'processing' },
  CLOSED: { label: 'Đã chốt', color: 'success' },
  REOPEN_REQUESTED: { label: 'Chờ duyệt mở lại', color: 'warning' },
} as const satisfies Record<string, StatusMeta>;

export type SettlementPeriodStatus = keyof typeof SETTLEMENT_PERIOD_STATUS;

export const REOPEN_REQUEST_STATUS = {
  PENDING: { label: 'Chờ duyệt', color: 'warning' },
  APPROVED: { label: 'Đã duyệt', color: 'success' },
  REJECTED: { label: 'Từ chối', color: 'error' },
} as const satisfies Record<string, StatusMeta>;

/** Thay đổi đến sau khi chốt kỳ (BR-24, Đ-68). */
export const DISCREPANCY_STATUS = {
  OPEN: { label: 'Đang mở', color: 'warning' },
  RESOLVED: { label: 'Đã xử lý', color: 'success' },
  IGNORED: { label: 'Đã bỏ qua', color: 'default' },
} as const satisfies Record<string, StatusMeta>;

export type DiscrepancyStatus = keyof typeof DISCREPANCY_STATUS;

export const CORRECTION_STATUS = {
  PENDING_APPROVAL: { label: 'Chờ Kế toán duyệt', color: 'warning' },
  APPLIED: { label: 'Đã áp dụng', color: 'success' },
  REJECTED: { label: 'Từ chối', color: 'error' },
} as const satisfies Record<string, StatusMeta>;

/** Cờ trên dòng bảng kê (BR-18, BR-22, BR-23). */
export const STATEMENT_FLAG = {
  edited: { label: 'Đã sửa số liệu', color: 'warning' },
  backfilled: { label: 'Nhập bù', color: 'purple' },
  late_entry: { label: 'Vào kỳ muộn', color: 'orange' },
} as const satisfies Record<string, StatusMeta>;

/** Cờ của dữ kiện phát sinh (BR-14); `edited` và `backfilled` dùng nhãn của {@link STATEMENT_FLAG}. */
export const FACT_FLAG = {
  distance_unavailable: { label: 'Không đo được quãng đường', color: 'warning' },
  odometer_from_device: { label: 'Km theo thiết bị', color: 'default' },
  odometer_anomaly: { label: 'Km đồng hồ lệch thiết bị', color: 'warning' },
  handled_by_missing: { label: 'Không ghi nhận người bốc xếp', color: 'warning' },
} as const satisfies Record<string, StatusMeta>;

export const CORRECTION_FIELD = {
  ODOMETER_START: 'Km đầu',
  ODOMETER_END: 'Km cuối',
  ARRIVED_AT: 'Giờ đến điểm',
  WORK_STARTED_AT: 'Giờ bắt đầu bốc/dỡ',
  DONE_AT: 'Giờ hoàn thành',
  DEPARTED_AT: 'Giờ rời điểm',
  HANDLED_BY: 'Người bốc xếp',
} as const satisfies Record<string, string>;

export type CorrectionField = keyof typeof CORRECTION_FIELD;

export const HANDLED_BY = {
  DRIVER: 'Tài xế',
  WAREHOUSE: 'Kho',
  HIRED: 'Thuê ngoài',
} as const satisfies Record<string, string>;
