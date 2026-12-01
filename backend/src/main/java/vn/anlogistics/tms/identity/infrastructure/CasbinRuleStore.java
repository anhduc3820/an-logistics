package vn.anlogistics.tms.identity.infrastructure;

import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Đọc {@code identity.casbin_rule} và {@code identity.authz_policy_version} bằng {@link JdbcClient}, nên tham gia giao
 * dịch đang chạy (ADR-25).
 */
@Component
public class CasbinRuleStore implements PolicySource {

    private final JdbcClient jdbc;

    CasbinRuleStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public long currentVersion() {
        return jdbc.sql("select version from identity.authz_policy_version where id = 1")
                .query(Long.class)
                .single();
    }

    @Override
    public List<PolicyRow> fetch() {
        return jdbc.sql("select ptype, v0, v1, v2, v3, v4, v5 from identity.casbin_rule")
                .query((rs, row) -> {
                    var values = new ArrayList<String>();
                    for (int column = 2; column <= 7; column++) {
                        var value = rs.getString(column);
                        if (value == null) {
                            break;
                        }
                        values.add(value);
                    }
                    return new PolicyRow(rs.getString(1), List.copyOf(values));
                })
                .list();
    }
}
