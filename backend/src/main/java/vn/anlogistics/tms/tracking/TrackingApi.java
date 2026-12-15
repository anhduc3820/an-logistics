package vn.anlogistics.tms.tracking;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Giao diện công khai duy nhất của phân hệ tracking cho phân hệ khác (tab 1 § Cấu trúc bên trong một phân hệ). */
public interface TrackingApi {

    /** Vị trí mới nhất của xe: chỉ toạ độ và lúc ghi, không biển số, tốc độ hay hướng (ADR-28, Đ-47). */
    record VehiclePosition(double lat, double lon, Instant recordedAt) {}

    /** Cho trang theo dõi đơn của {@code notification}: chỉ đọc, không cache (ADR-20). */
    Optional<VehiclePosition> latestPosition(UUID companyId, UUID vehicleId);
}
