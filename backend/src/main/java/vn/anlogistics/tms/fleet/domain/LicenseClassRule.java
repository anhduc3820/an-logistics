package vn.anlogistics.tms.fleet.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/** Một dòng quy tắc từ {@code fleet.license_class_rules} (Đ-14, BR-08). */
public record LicenseClassRule(
        String licenseClass,
        LicenseScheme scheme,
        String vehicleKind,
        WeightBasis weightBasis,
        @Nullable BigDecimal minWeightKg,
        @Nullable BigDecimal maxWeightKg,
        @Nullable BigDecimal maxTrailerGrossKg,
        boolean allowsSemiTrailer,
        String legalRef,
        LocalDate effectiveFrom,
        @Nullable LocalDate effectiveTo) {

    public boolean isEffectiveOn(LocalDate startDate, LocalDate endDate) {
        if (startDate.isBefore(effectiveFrom)) {
            return false;
        }
        return effectiveTo == null || !endDate.isAfter(effectiveTo);
    }
}
