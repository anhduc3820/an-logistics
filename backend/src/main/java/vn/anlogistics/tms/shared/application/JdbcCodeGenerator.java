package vn.anlogistics.tms.shared.application;

import java.time.Clock;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.shared.BusinessTime;
import vn.anlogistics.tms.shared.CodeGenerator;
import vn.anlogistics.tms.shared.CodePrefix;

/**
 * Bộ đếm theo tháng trên {@code shared.code_counters} (Đ-05, Đ-27). {@code insert … on conflict do update … returning}
 * khoá dòng đếm, nên nhiều giao dịch song song không ra trùng mã.
 */
@Component
class JdbcCodeGenerator implements CodeGenerator {

    private static final DateTimeFormatter YYMM = DateTimeFormatter.ofPattern("yyMM");

    private final JdbcClient jdbc;
    private final Clock clock;

    JdbcCodeGenerator(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public String next(UUID companyId, CodePrefix prefix) {
        var yymm = YearMonth.now(clock.withZone(BusinessTime.BUSINESS_ZONE)).format(YYMM);
        int value = jdbc.sql("""
                        insert into shared.code_counters (company_id, prefix, yymm, last_value)
                        values (:company, :prefix, :yymm, 1)
                        on conflict (company_id, prefix, yymm)
                        do update set last_value = shared.code_counters.last_value + 1
                        returning last_value""")
                .param("company", companyId)
                .param("prefix", prefix.name())
                .param("yymm", yymm)
                .query(Integer.class)
                .single();
        return "%s-%s-%05d".formatted(prefix.name(), yymm, value);
    }
}
