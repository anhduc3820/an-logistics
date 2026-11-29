package vn.anlogistics.tms.shared.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;
import vn.anlogistics.tms.IntegrationTestBase;
import vn.anlogistics.tms.shared.CodePrefix;

/** Mã hiển thị DH-yyMM-nnnnn / CX-yyMM-nnnnn, đếm lại theo tháng giờ Việt Nam (ADR-14, Đ-05, Đ-27). */
class CodeGeneratorIT extends IntegrationTestBase {

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TransactionTemplate tx;

    private String next(JdbcCodeGenerator generator, UUID company, CodePrefix prefix) {
        String code = tx.execute(status -> generator.next(company, prefix));
        return java.util.Objects.requireNonNull(code);
    }

    @Test
    void parallelCallsNeverDuplicate() throws Exception {
        var company = UUID.randomUUID();
        var generator = new JdbcCodeGenerator(jdbc, Clock.fixed(Instant.parse("2026-12-10T03:00:00Z"), ZoneOffset.UTC));
        var codes = ConcurrentHashMap.<String>newKeySet();
        var tasks = new ArrayList<Callable<Void>>();
        for (int i = 0; i < 50; i++) {
            tasks.add(() -> {
                codes.add(tx.execute(status -> generator.next(company, CodePrefix.DH)));
                return null;
            });
        }
        try (var pool = Executors.newFixedThreadPool(10)) {
            for (var future : pool.invokeAll(tasks)) {
                future.get();
            }
        }
        assertThat(codes).hasSize(50).contains("DH-2612-00001", "DH-2612-00050");
    }

    @Test
    void restartsEachVietnamMonth() {
        var company = UUID.randomUUID();
        // 2026-11-30T16:59:59Z = 23:59:59 ngày 30/11 giờ Việt Nam
        var november = new JdbcCodeGenerator(jdbc, Clock.fixed(Instant.parse("2026-11-30T16:59:59Z"), ZoneOffset.UTC));
        // 2026-11-30T17:00:00Z = 00:00 ngày 01/12 giờ Việt Nam
        var december = new JdbcCodeGenerator(jdbc, Clock.fixed(Instant.parse("2026-11-30T17:00:00Z"), ZoneOffset.UTC));

        assertThat(next(november, company, CodePrefix.CX)).isEqualTo("CX-2611-00001");
        assertThat(next(november, company, CodePrefix.CX)).isEqualTo("CX-2611-00002");
        assertThat(next(december, company, CodePrefix.CX)).isEqualTo("CX-2612-00001");
    }

    @Test
    void countersAreSeparatePerCompanyAndPrefix() {
        var a = UUID.randomUUID();
        var b = UUID.randomUUID();
        var generator = new JdbcCodeGenerator(jdbc, Clock.fixed(Instant.parse("2026-12-10T03:00:00Z"), ZoneOffset.UTC));

        assertThat(next(generator, a, CodePrefix.DH)).isEqualTo("DH-2612-00001");
        assertThat(next(generator, b, CodePrefix.DH)).isEqualTo("DH-2612-00001");
        assertThat(next(generator, a, CodePrefix.CX)).isEqualTo("CX-2612-00001");
    }
}
