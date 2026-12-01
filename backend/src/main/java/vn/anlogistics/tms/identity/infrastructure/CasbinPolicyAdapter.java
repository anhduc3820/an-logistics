package vn.anlogistics.tms.identity.infrastructure;

import java.util.ArrayList;
import java.util.List;
import org.casbin.jcasbin.model.Model;
import org.casbin.jcasbin.persist.Adapter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * jCasbin chỉ đọc qua đây, từ bản {@link PolicyReloader} đã lấy trước; ghi chính sách đi qua {@link CasbinRuleStore}
 * trong use case của {@code identity} (ADR-21, ADR-25).
 */
final class CasbinPolicyAdapter implements Adapter {

    private static final Logger log = LoggerFactory.getLogger(CasbinPolicyAdapter.class);

    private volatile List<PolicyRow> staged = List.of();

    /**
     * Chỉ giữ dòng đúng mô hình ({@code p} hoặc {@code g}, ba giá trị). Dòng hỏng làm jCasbin lỗi giữa chừng sau khi
     * đã xoá bộ nhớ, nên bị bỏ qua (quyền của dòng đó không được cấp); phần còn lại, gồm cả quyền vừa thu hồi, vẫn có
     * hiệu lực. Không ghi giá trị dòng ra log: {@code v0} của dòng {@code g} là mã người dùng.
     */
    void stage(List<PolicyRow> rows) {
        var valid = rows.stream().filter(CasbinPolicyAdapter::fitsModel).toList();
        if (valid.size() != rows.size()) {
            log.error("Ignored {} malformed rows of identity.casbin_rule", rows.size() - valid.size());
        }
        staged = valid;
    }

    private static boolean fitsModel(PolicyRow row) {
        return ("p".equals(row.ptype()) || "g".equals(row.ptype()))
                && row.values().size() == 3;
    }

    @Override
    public void loadPolicy(Model model) {
        for (var row : staged) {
            model.addPolicy(row.ptype(), row.ptype(), new ArrayList<>(row.values()));
        }
    }

    @Override
    public void savePolicy(Model model) {
        throw readOnly();
    }

    @Override
    public void addPolicy(String sec, String ptype, List<String> rule) {
        throw readOnly();
    }

    @Override
    public void removePolicy(String sec, String ptype, List<String> rule) {
        throw readOnly();
    }

    @Override
    public void removeFilteredPolicy(String sec, String ptype, int fieldIndex, String... fieldValues) {
        throw readOnly();
    }

    private static UnsupportedOperationException readOnly() {
        return new UnsupportedOperationException("Policy is written only by identity use cases (ADR-21, ADR-25)");
    }
}
