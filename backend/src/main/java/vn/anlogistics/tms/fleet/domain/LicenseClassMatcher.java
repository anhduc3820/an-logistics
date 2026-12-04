package vn.anlogistics.tms.fleet.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * Đối chiếu hạng GPLX với xe và rơ-moóc theo BR-08 và Đ-14:
 *
 * <ul>
 *   <li>GPLX phải còn hạn mọi ngày của chuyến ({@code expiresOn >= tripEndDate}).
 *   <li>Quy tắc {@code LAW_2024} xét theo khối lượng toàn bộ ({@code GROSS}); {@code LEGACY_2017} xét theo tải trọng
 *       ({@code PAYLOAD}).
 *   <li>Xe thiếu khối lượng mà quy tắc cần thì chặn với mã {@code MISSING_VEHICLE_WEIGHT}.
 *   <li>Chuyến kéo rơ-moóc / sơ mi rơ-moóc cần quy tắc cho phép kéo tương ứng.
 * </ul>
 */
public final class LicenseClassMatcher {

    public static final BigDecimal DEFAULT_UNLICENSED_TRAILER_MAX_KG = BigDecimal.valueOf(750);

    public record VehicleSpec(
            String kind,
            @Nullable BigDecimal payloadKg,
            @Nullable BigDecimal grossWeightKg) {}

    public record TrailerSpec(boolean semiTrailer, @Nullable BigDecimal grossWeightKg) {}

    public record DriverLicense(
            LicenseScheme scheme,
            List<String> licenseClasses,
            @Nullable LocalDate expiresOn) {}

    public record MatchResult(
            boolean eligible,
            @Nullable String reasonCode,
            @Nullable String matchedClass) {
        public static MatchResult ok(String matchedClass) {
            return new MatchResult(true, null, matchedClass);
        }

        public static MatchResult fail(String reasonCode) {
            return new MatchResult(false, reasonCode, null);
        }
    }

    private enum RuleOutcome {
        MATCHED,
        MISSING_WEIGHT,
        NOT_MATCHED
    }

    private LicenseClassMatcher() {}

    public static MatchResult evaluate(
            VehicleSpec vehicle,
            @Nullable TrailerSpec trailer,
            List<DriverLicense> licenses,
            LocalDate tripStartDate,
            LocalDate tripEndDate,
            List<LicenseClassRule> rules) {
        var validLicenses = licenses.stream()
                .filter(lic -> lic.expiresOn() != null
                        && !lic.expiresOn().isBefore(tripStartDate)
                        && !lic.expiresOn().isBefore(tripEndDate))
                .toList();
        if (validLicenses.isEmpty()) {
            return MatchResult.fail("LICENSE_EXPIRED");
        }

        var activeRules = rules.stream()
                .filter(rule -> rule.isEffectiveOn(tripStartDate, tripEndDate))
                .toList();

        boolean sawMissingWeight = false;
        for (var license : validLicenses) {
            var normalizedClasses = license.licenseClasses().stream()
                    .map(c -> c.trim().toUpperCase(Locale.ROOT))
                    .toList();
            for (var rule : activeRules) {
                if (rule.scheme() != license.scheme()) {
                    continue;
                }
                if (!normalizedClasses.contains(rule.licenseClass().toUpperCase(Locale.ROOT))) {
                    continue;
                }
                var outcome = matchRule(vehicle, trailer, rule);
                if (outcome == RuleOutcome.MATCHED) {
                    return MatchResult.ok(rule.licenseClass());
                }
                if (outcome == RuleOutcome.MISSING_WEIGHT) {
                    sawMissingWeight = true;
                }
            }
        }
        return sawMissingWeight
                ? MatchResult.fail("MISSING_VEHICLE_WEIGHT")
                : MatchResult.fail("LICENSE_CLASS_MISMATCH");
    }

    /** Tính danh sách các hạng GPLX phù hợp cho một xe (hiển thị "hạng cần có" theo Đ-14). */
    public static List<String> requiredClassesFor(
            VehicleSpec vehicle, @Nullable TrailerSpec trailer, LocalDate onDate, List<LicenseClassRule> rules) {
        var matched = new LinkedHashSet<String>();
        for (var rule : rules) {
            if (!rule.isEffectiveOn(onDate, onDate)) {
                continue;
            }
            if (matchRule(vehicle, trailer, rule) == RuleOutcome.MATCHED) {
                matched.add(rule.licenseClass() + " (" + rule.scheme().name() + ")");
            }
        }
        return List.copyOf(matched);
    }

    private static RuleOutcome matchRule(VehicleSpec vehicle, @Nullable TrailerSpec trailer, LicenseClassRule rule) {
        if (!rule.vehicleKind().equalsIgnoreCase(vehicle.kind())) {
            return RuleOutcome.NOT_MATCHED;
        }
        if ("TRUCK".equalsIgnoreCase(vehicle.kind())) {
            var weight = rule.weightBasis() == WeightBasis.GROSS ? vehicle.grossWeightKg() : vehicle.payloadKg();
            if (weight == null) {
                return RuleOutcome.MISSING_WEIGHT;
            }
            if (rule.minWeightKg() != null && weight.compareTo(rule.minWeightKg()) <= 0) {
                return RuleOutcome.NOT_MATCHED;
            }
            if (rule.maxWeightKg() != null && weight.compareTo(rule.maxWeightKg()) > 0) {
                return RuleOutcome.NOT_MATCHED;
            }
        }
        if (trailer != null) {
            if (trailer.semiTrailer()) {
                return rule.allowsSemiTrailer() ? RuleOutcome.MATCHED : RuleOutcome.NOT_MATCHED;
            }
            var allowedTrailerKg =
                    rule.maxTrailerGrossKg() != null ? rule.maxTrailerGrossKg() : DEFAULT_UNLICENSED_TRAILER_MAX_KG;
            if (trailer.grossWeightKg() == null) {
                return rule.maxTrailerGrossKg() != null ? RuleOutcome.MATCHED : RuleOutcome.MISSING_WEIGHT;
            }
            if (trailer.grossWeightKg().compareTo(allowedTrailerKg) > 0) {
                return RuleOutcome.NOT_MATCHED;
            }
        }
        return RuleOutcome.MATCHED;
    }
}
