package vn.anlogistics.tms.shared.events;

/**
 * Sự kiện mang đủ dữ liệu cho nơi nhận không được gọi phân hệ phát (ADR-22, Đ-07, Đ-24): có thêm {@code schemaVersion},
 * tăng khi đổi cấu trúc (ADR-24 § Hệ quả).
 */
public interface CarriedStateEvent extends DomainEvent {

    int schemaVersion();
}
