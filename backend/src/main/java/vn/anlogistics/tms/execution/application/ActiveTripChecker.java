package vn.anlogistics.tms.execution.application;

import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Kiểm tra tài xế có chuyến đang chạy ({@code IN_PROGRESS}) hay không để áp dụng BR-27 khi đóng ca. Ở P07 mặc định
 * trả {@code false}; P09 nối vào {@code DispatchApi}.
 */
public interface ActiveTripChecker {

    boolean hasTripInProgress(UUID companyId, UUID driverUserId);

    @Component
    class DefaultActiveTripChecker implements ActiveTripChecker {
        @Override
        public boolean hasTripInProgress(UUID companyId, UUID driverUserId) {
            return false;
        }
    }
}
