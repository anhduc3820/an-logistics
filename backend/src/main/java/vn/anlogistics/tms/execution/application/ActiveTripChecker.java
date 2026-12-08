package vn.anlogistics.tms.execution.application;

import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.dispatch.DispatchApi;

/** Kiểm tra tài xế có chuyến đang chạy hay không để áp dụng BR-27 khi đóng ca. */
public interface ActiveTripChecker {

    boolean hasTripInProgress(UUID companyId, UUID driverUserId);

    @Component
    class DispatchActiveTripChecker implements ActiveTripChecker {

        private final DispatchApi dispatch;

        DispatchActiveTripChecker(DispatchApi dispatch) {
            this.dispatch = dispatch;
        }

        @Override
        public boolean hasTripInProgress(UUID companyId, UUID driverUserId) {
            return dispatch.hasTripInProgress(companyId, driverUserId);
        }
    }
}
