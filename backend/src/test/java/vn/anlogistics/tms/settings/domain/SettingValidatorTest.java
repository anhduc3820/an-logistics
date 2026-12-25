package vn.anlogistics.tms.settings.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;

class SettingValidatorTest {

    @Test
    void registryContainsExactly25KeysOfD12And11ReasonGroups() {
        assertThat(SettingKey.all()).hasSize(35);
        assertThat(ReasonGroup.values()).hasSize(11);
        assertThat(ReasonGroup.parse("CANCEL")).isEqualTo(ReasonGroup.CANCEL);
        assertThatThrownBy(() -> ReasonGroup.parse("UNKNOWN"))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(ex -> ((BusinessRuleViolation) ex).code())
                .isEqualTo(ErrorCode.VALIDATION_FAILED);
    }

    @Test
    void recurringLeadDaysAcceptsZeroToFourteenOnly() {
        assertThat(SettingValidator.validateAndNormalize(SettingKey.ORDER_RECURRING_LEAD_DAYS, 0))
                .isEqualTo(0);
        assertThat(SettingValidator.validateAndNormalize(SettingKey.ORDER_RECURRING_LEAD_DAYS, 14))
                .isEqualTo(14);
        assertThatThrownBy(() -> SettingValidator.validateAndNormalize(SettingKey.ORDER_RECURRING_LEAD_DAYS, 15))
                .isInstanceOf(BusinessRuleViolation.class);
        assertThatThrownBy(() -> SettingValidator.validateAndNormalize(SettingKey.ORDER_RECURRING_LEAD_DAYS, -1))
                .isInstanceOf(BusinessRuleViolation.class);
    }

    @Test
    void trackingLinkExpireDaysAcceptsOneToNinetyOnly() {
        assertThat(SettingValidator.validateAndNormalize(SettingKey.TRACKING_LINK_EXPIRE_DAYS, 1))
                .isEqualTo(1);
        assertThat(SettingValidator.validateAndNormalize(SettingKey.TRACKING_LINK_EXPIRE_DAYS, 90))
                .isEqualTo(90);
        assertThatThrownBy(() -> SettingValidator.validateAndNormalize(SettingKey.TRACKING_LINK_EXPIRE_DAYS, 0))
                .isInstanceOf(BusinessRuleViolation.class);
        assertThatThrownBy(() -> SettingValidator.validateAndNormalize(SettingKey.TRACKING_LINK_EXPIRE_DAYS, 91))
                .isInstanceOf(BusinessRuleViolation.class);
    }

    @Test
    void validatesEverySettingType() {
        assertThat(SettingValidator.validateAndNormalize(SettingKey.GEOFENCE_DEFAULT_RADIUS_M, 250))
                .isEqualTo(250);
        assertThat(SettingValidator.validateAndNormalize(SettingKey.DISPATCH_RETURN_AUTO_ATTACH, true))
                .isEqualTo(true);
        assertThat(SettingValidator.validateAndNormalize(SettingKey.DRIVER_MIN_APP_VERSION, " 1.2.3 "))
                .isEqualTo("1.2.3");
        assertThat(SettingValidator.validateAndNormalize(SettingKey.SOS_HOTLINE, " 0901234567 "))
                .isEqualTo("0901234567");
        assertThat(SettingValidator.validateAndNormalize(SettingKey.SETTLEMENT_DEFAULT_PERIOD_TYPE, "WEEK"))
                .isEqualTo("WEEK");
        assertThat(SettingValidator.validateAndNormalize(SettingKey.FLEET_REMINDER_DAYS, List.of(30, 15, 7)))
                .isEqualTo(List.of(30, 15, 7));
        var id = UUID.randomUUID().toString();
        assertThat(SettingValidator.validateAndNormalize(SettingKey.SOS_ONCALL_USER_IDS, List.of(id)))
                .isEqualTo(List.of(id));
    }

    @Test
    void rejectsOutOfRangeAndInvalidValues() {
        assertThatThrownBy(() -> SettingValidator.validateAndNormalize(SettingKey.GEOFENCE_DEFAULT_RADIUS_M, null))
                .isInstanceOf(BusinessRuleViolation.class);
        assertThatThrownBy(() -> SettingValidator.validateAndNormalize(SettingKey.GEOFENCE_DEFAULT_RADIUS_M, 5))
                .isInstanceOf(BusinessRuleViolation.class);
        assertThatThrownBy(() -> SettingValidator.validateAndNormalize(SettingKey.GEOFENCE_DEFAULT_RADIUS_M, 12.5))
                .isInstanceOf(BusinessRuleViolation.class);
        assertThatThrownBy(() -> SettingValidator.validateAndNormalize(SettingKey.DISPATCH_RETURN_AUTO_ATTACH, "yes"))
                .isInstanceOf(BusinessRuleViolation.class);
        assertThatThrownBy(() -> SettingValidator.validateAndNormalize(SettingKey.DRIVER_MIN_APP_VERSION, "v1"))
                .isInstanceOf(BusinessRuleViolation.class);
        assertThatThrownBy(() -> SettingValidator.validateAndNormalize(SettingKey.SOS_HOTLINE, 123))
                .isInstanceOf(BusinessRuleViolation.class);
        assertThatThrownBy(() -> SettingValidator.validateAndNormalize(
                        SettingKey.SOS_HOTLINE, "1234567890123456789012345678901"))
                .isInstanceOf(BusinessRuleViolation.class);
        assertThatThrownBy(
                        () -> SettingValidator.validateAndNormalize(SettingKey.SETTLEMENT_DEFAULT_PERIOD_TYPE, "YEAR"))
                .isInstanceOf(BusinessRuleViolation.class);
        assertThatThrownBy(() -> SettingValidator.validateAndNormalize(SettingKey.FLEET_REMINDER_DAYS, "not-list"))
                .isInstanceOf(BusinessRuleViolation.class);
        assertThatThrownBy(() -> SettingValidator.validateAndNormalize(SettingKey.SOS_ONCALL_USER_IDS, "not-list"))
                .isInstanceOf(BusinessRuleViolation.class);
        assertThatThrownBy(() -> SettingValidator.validateAndNormalize(SettingKey.SOS_ONCALL_USER_IDS, List.of(123)))
                .isInstanceOf(BusinessRuleViolation.class);
        assertThatThrownBy(() ->
                        SettingValidator.validateAndNormalize(SettingKey.SOS_ONCALL_USER_IDS, List.of("not-a-uuid")))
                .isInstanceOf(BusinessRuleViolation.class);
    }

    @Test
    void BR23_cutoffTimeMustBeHourAndMinute() {
        assertThat(SettingValidator.validateAndNormalize(SettingKey.BUSINESS_DAY_CUTOFF_TIME, " 05:30 "))
                .isEqualTo("05:30");
        for (var bad : List.of("24:00", "4:00", "04:60", "04:00:00")) {
            assertThatThrownBy(() -> SettingValidator.validateAndNormalize(SettingKey.BUSINESS_DAY_CUTOFF_TIME, bad))
                    .isInstanceOf(BusinessRuleViolation.class);
        }
    }

    private static Object type(String code, String start, String end, Object breakMinutes) {
        return java.util.Map.of("code", code, "start", start, "end", end, "breakMinutes", breakMinutes);
    }

    @Test
    void shiftTypesAcceptsDefaultsAndNormalizes() {
        assertThat(SettingValidator.validateAndNormalize(SettingKey.SHIFT_TYPES, SettingKey.SHIFT_TYPES.defaultValue()))
                .isEqualTo(SettingKey.SHIFT_TYPES.defaultValue());
    }

    @Test
    void shiftTypesRejectsBadTimeNegativeBreakDuplicateCodeAndEmptyList() {
        for (Object bad : List.of(
                List.of(type("A", "25:00", "02:00", 60)),
                List.of(type("A", "08:00", "20:00", -1)),
                List.of(type("A", "08:00", "20:00", 60), type("A", "17:00", "02:00", 60)),
                List.of())) {
            assertThatThrownBy(() -> SettingValidator.validateAndNormalize(SettingKey.SHIFT_TYPES, bad))
                    .isInstanceOf(BusinessRuleViolation.class);
        }
    }
}
