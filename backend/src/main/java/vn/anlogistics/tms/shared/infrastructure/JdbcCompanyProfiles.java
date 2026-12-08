package vn.anlogistics.tms.shared.infrastructure;

import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.shared.CompanyProfiles;

@Component
class JdbcCompanyProfiles implements CompanyProfiles {

    private final JdbcClient jdbc;

    JdbcCompanyProfiles(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Profile get(UUID companyId) {
        return jdbc.sql("""
                        select name, transport_license_no, address_text, phone
                        from shared.companies where id = :id""")
                .param("id", companyId)
                .query((rs, rowNum) -> new Profile(
                        rs.getString("name"),
                        rs.getString("transport_license_no"),
                        rs.getString("address_text"),
                        rs.getString("phone")))
                .single();
    }
}
