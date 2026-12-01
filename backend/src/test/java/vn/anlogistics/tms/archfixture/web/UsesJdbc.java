package vn.anlogistics.tms.archfixture.web;

import org.springframework.jdbc.core.simple.JdbcClient;

/** Lớp mẫu cho UseCaseRulesTest: web đọc thẳng cơ sở dữ liệu. Không phải bean của ứng dụng. */
public class UsesJdbc {
    public long count(JdbcClient jdbc) {
        return jdbc.sql("select 1").query(Long.class).single();
    }
}
