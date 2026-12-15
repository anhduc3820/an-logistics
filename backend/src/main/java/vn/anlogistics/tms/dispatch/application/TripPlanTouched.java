package vn.anlogistics.tms.dispatch.application;

import java.util.UUID;

/**
 * Tín hiệu nội bộ của {@code dispatch}: thứ tự điểm dừng của chuyến đổi mà không có sự kiện nghiệp vụ nào đi kèm (tài
 * xế đổi thứ tự, Đ-47). {@link TripStopPlanPublisher} nghe để phát {@code TripStopPlanChanged}.
 */
record TripPlanTouched(UUID companyId, UUID tripId) {}
