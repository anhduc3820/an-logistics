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
