package vn.anlogistics.tms.fleet.infrastructure;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import vn.anlogistics.tms.fleet.domain.LicenseClassRule;
import vn.anlogistics.tms.fleet.domain.LicenseScheme;
import vn.anlogistics.tms.fleet.domain.WeightBasis;

@Repository
public class LicenseClassRuleStore {

    private final NamedParameterJdbcTemplate jdbc;

    public LicenseClassRuleStore(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Cacheable(cacheNames = "license-class-rules", key = "T(vn.anlogistics.tms.shared.CacheKeys).global('all')")
    public List<LicenseClassRule> listAll() {
        return jdbc.query("""
                select license_class, scheme, vehicle_kind, weight_basis,
                       min_weight_kg, max_weight_kg, max_trailer_gross_kg, allows_semi_trailer,
                       legal_ref, effective_from, effective_to
                from fleet.license_class_rules
                order by scheme, vehicle_kind, license_class, effective_from
                """, new MapSqlParameterSource(), this::mapRow);
    }

    private LicenseClassRule mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new LicenseClassRule(
                rs.getString("license_class"),
                LicenseScheme.valueOf(rs.getString("scheme")),
                rs.getString("vehicle_kind"),
                WeightBasis.valueOf(rs.getString("weight_basis")),
                rs.getBigDecimal("min_weight_kg"),
                rs.getBigDecimal("max_weight_kg"),
                rs.getBigDecimal("max_trailer_gross_kg"),
                rs.getBoolean("allows_semi_trailer"),
                rs.getString("legal_ref"),
                rs.getDate("effective_from").toLocalDate(),
                toLocalDate(rs.getDate("effective_to")));
    }

    private static @Nullable LocalDate toLocalDate(@Nullable Date date) {
        return date == null ? null : date.toLocalDate();
    }
}
