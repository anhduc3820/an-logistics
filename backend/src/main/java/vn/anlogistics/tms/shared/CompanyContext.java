package vn.anlogistics.tms.shared;

import java.util.Optional;
import java.util.UUID;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Ngữ cảnh của lời gọi hiện tại: người thực hiện và công ty (miền Casbin = company_id, tab 7). Việc nền không có
 * phiên nên dùng {@link Actor#system()} và lấy company_id từ dữ liệu đang xử lý.
 */
@Component
public class CompanyContext {

    /** Người đang đăng nhập; không có phiên thì rỗng. */
    public Optional<Actor> currentActor() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof ActorPrincipal principal) {
            return Optional.of(principal.actor());
        }
        return Optional.empty();
    }

    /** Công ty của người đang đăng nhập; gọi khi chưa đăng nhập là lỗi lập trình. */
    public UUID requireCompanyId() {
        return currentActor()
                .map(Actor::companyId)
                .orElseThrow(() -> new IllegalStateException("No company in the current context"));
    }
}
