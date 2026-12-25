package vn.anlogistics.tms.settings;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * Danh mục đúng 28 khoá cài đặt của hệ thống (PLT-05, Đ-12). Khai báo trong mã kèm kiểu, giới hạn và mặc định; cơ sở
 * dữ liệu chỉ giữ giá trị JSONB. Ngưỡng bảo mật không nằm ở đây (biến môi trường).
 */
public final class SettingKey<T> {

    public enum ValueType {
        INTEGER,
        BOOLEAN,
        STRING,
        ENUM,
        INTEGER_LIST,
        UUID_LIST,
        OBJECT_LIST
    }

    public static final SettingKey<Integer> GEOFENCE_DEFAULT_RADIUS_M =
            integer("geofence.default_radius_m", 200, 10, 5000);
    public static final SettingKey<Integer> ODOMETER_DEVIATION_PCT = integer("odometer.deviation_pct", 15, 1, 100);
    public static final SettingKey<Integer> SYNC_CLOCK_SKEW_MIN = integer("sync.clock_skew_min", 10, 1, 120);
    public static final SettingKey<Integer> SYNC_PENDING_WARN_MIN = integer("sync.pending_warn_min", 30, 1, 1440);
    public static final SettingKey<Integer> DRIVER_HISTORY_DAYS = integer("driver.history_days", 7, 1, 90);
    public static final SettingKey<String> DRIVER_MIN_APP_VERSION =
            new SettingKey<>("driver.min_app_version", ValueType.STRING, "1.0.0", null, null, List.of());
    public static final SettingKey<List<Integer>> FLEET_REMINDER_DAYS =
            new SettingKey<>("fleet.reminder_days", ValueType.INTEGER_LIST, List.of(30, 15, 7), 1, 365, List.of());
    public static final SettingKey<Integer> EDIT_APPROVAL_THRESHOLD_PCT =
            integer("edit.approval_threshold_pct", 10, 0, 100);
    public static final SettingKey<Integer> SHIFT_AUTO_CLOSE_IDLE_H = integer("shift.auto_close_idle_h", 2, 1, 24);
    public static final SettingKey<Integer> DISPATCH_UNSEEN_ALERT_MIN =
            integer("dispatch.unseen_alert_min", 15, 1, 240);
    /** Số phút trước giờ đi dự kiến mà tài xế chưa nhận chuyến thì báo điều phối (BR-29). */
    public static final SettingKey<Integer> DISPATCH_NOT_ACCEPTED_ALERT_MIN =
            integer("dispatch.not_accepted_alert_min", 60, 0, 1440);

    /** Số phút sau giờ đi dự kiến mà chuyến đã nhận chưa chạy thì báo điều phối (BR-29). */
    public static final SettingKey<Integer> DISPATCH_NOT_STARTED_ALERT_MIN =
            integer("dispatch.not_started_alert_min", 15, 0, 1440);

    /** Khung giờ của điểm còn chừng này phút mà xe chưa đến thì báo điều phối; 0 là tắt (BR-29). */
    public static final SettingKey<Integer> DISPATCH_LATE_ALERT_MIN = integer("dispatch.late_alert_min", 30, 0, 1440);

    public static final SettingKey<Integer> KPI_ON_TIME_TOLERANCE_MIN =
            integer("kpi.on_time_tolerance_min", 15, 0, 240);
    /** Mục tiêu của các chỉ số vận hành (tab 2 § Chỉ số vận hành); chỉ để hiển thị. */
    public static final SettingKey<Integer> KPI_TARGET_EVIDENCE_PCT = integer("kpi.target_evidence_pct", 98, 0, 100);

    public static final SettingKey<Integer> KPI_TARGET_KM_VALID_PCT = integer("kpi.target_km_valid_pct", 95, 0, 100);
    public static final SettingKey<Integer> KPI_TARGET_BACKFILL_MAX_PCT =
            integer("kpi.target_backfill_max_pct", 5, 0, 100);
    public static final SettingKey<Integer> KPI_TARGET_DEVICE_POSITION_PCT =
            integer("kpi.target_device_position_pct", 90, 0, 100);
    public static final SettingKey<Integer> TRACKING_POLL_INTERVAL_S = integer("tracking.poll_interval_s", 30, 5, 300);
    public static final SettingKey<Integer> TRACKING_STALE_ALERT_MIN = integer("tracking.stale_alert_min", 10, 1, 240);
    public static final SettingKey<Integer> STATEMENT_PHOTO_LINK_DAYS =
            integer("statement.photo_link_days", 90, 1, 730);
    public static final SettingKey<String> SETTLEMENT_DEFAULT_PERIOD_TYPE = new SettingKey<>(
            "settlement.default_period_type",
            ValueType.ENUM,
            "MONTH",
            null,
            null,
            List.of("WEEK", "SEMI_MONTH", "MONTH"));
    public static final SettingKey<String> SETTLEMENT_DEFAULT_ASSIGNMENT_RULE = new SettingKey<>(
            "settlement.default_assignment_rule",
            ValueType.ENUM,
            "LAST_DELIVERY_DONE",
            null,
            null,
            List.of("LAST_DELIVERY_DONE", "FIRST_PICKUP_DONE", "PAPERWORK_RECEIVED"));
    public static final SettingKey<Integer> RETENTION_PHOTO_MONTHS = integer("retention.photo_months", 24, 1, 120);
    public static final SettingKey<Integer> RETENTION_LOCATION_MONTHS = integer("retention.location_months", 12, 1, 60);
    public static final SettingKey<Boolean> DISPATCH_RETURN_AUTO_ATTACH =
            new SettingKey<>("dispatch.return_auto_attach", ValueType.BOOLEAN, false, null, null, List.of());
    public static final SettingKey<List<String>> SOS_ONCALL_USER_IDS =
            new SettingKey<>("sos.oncall_user_ids", ValueType.UUID_LIST, List.of(), null, null, List.of());
    public static final SettingKey<String> SOS_HOTLINE =
            new SettingKey<>("sos.hotline", ValueType.STRING, "", null, 30, List.of());
    public static final SettingKey<Integer> SOS_ESCALATE_AFTER_MIN = integer("sos.escalate_after_min", 5, 1, 120);

    public static final SettingKey<Integer> PAPERWORK_ON_TIME_DAYS = integer("paperwork.on_time_days", 1, 1, 60);

    public static final SettingKey<Integer> DISPATCH_MAX_CUSTOMERS_PER_TRIP =
            integer("dispatch.max_customers_per_trip", 2, 1, 20);

    /** Giờ cắt ngày nghiệp vụ {@code HH:mm}, giờ Việt Nam (BR-23, Đ-48). */
    public static final SettingKey<String> BUSINESS_DAY_CUTOFF_TIME =
            new SettingKey<>("business_day.cutoff_time", ValueType.STRING, "04:00", null, null, List.of());

    /** Số ngày sinh đơn định kỳ trước ngày lấy hàng (ORD-06, Đ-49). */
    public static final SettingKey<Integer> ORDER_RECURRING_LEAD_DAYS = integer("order.recurring_lead_days", 1, 0, 14);

    /** Số ngày đường dẫn theo dõi đơn còn hiệu lực sau khi đơn kết thúc (TRK-04, Đ-47). */
    public static final SettingKey<Integer> TRACKING_LINK_EXPIRE_DAYS = integer("tracking_link.expire_days", 7, 1, 90);

    /** Kiểu ca để báo cáo "Giờ ca theo tài xế" (RPT-03, Đ-48 điểm 6): mỗi phần tử {@code code,start,end,breakMinutes}. */
    public static final SettingKey<List<Map<String, Object>>> SHIFT_TYPES = new SettingKey<>(
            "shift.types",
            ValueType.OBJECT_LIST,
            List.of(
                    Map.of("code", "DAY", "start", "08:00", "end", "20:00", "breakMinutes", 60),
                    Map.of("code", "NIGHT", "start", "17:00", "end", "02:00", "breakMinutes", 60)),
            null,
            null,
            List.of());

    private static final List<SettingKey<?>> ALL = List.of(
            GEOFENCE_DEFAULT_RADIUS_M,
            ODOMETER_DEVIATION_PCT,
            SYNC_CLOCK_SKEW_MIN,
            SYNC_PENDING_WARN_MIN,
            DRIVER_HISTORY_DAYS,
            DRIVER_MIN_APP_VERSION,
            FLEET_REMINDER_DAYS,
            EDIT_APPROVAL_THRESHOLD_PCT,
            SHIFT_AUTO_CLOSE_IDLE_H,
            DISPATCH_UNSEEN_ALERT_MIN,
            DISPATCH_NOT_ACCEPTED_ALERT_MIN,
            DISPATCH_NOT_STARTED_ALERT_MIN,
            DISPATCH_LATE_ALERT_MIN,
            KPI_ON_TIME_TOLERANCE_MIN,
            KPI_TARGET_EVIDENCE_PCT,
            KPI_TARGET_KM_VALID_PCT,
            KPI_TARGET_BACKFILL_MAX_PCT,
            KPI_TARGET_DEVICE_POSITION_PCT,
            TRACKING_POLL_INTERVAL_S,
            TRACKING_STALE_ALERT_MIN,
            STATEMENT_PHOTO_LINK_DAYS,
            SETTLEMENT_DEFAULT_PERIOD_TYPE,
            SETTLEMENT_DEFAULT_ASSIGNMENT_RULE,
            RETENTION_PHOTO_MONTHS,
            RETENTION_LOCATION_MONTHS,
            DISPATCH_RETURN_AUTO_ATTACH,
            SOS_ONCALL_USER_IDS,
            SOS_HOTLINE,
            SOS_ESCALATE_AFTER_MIN,
            PAPERWORK_ON_TIME_DAYS,
            DISPATCH_MAX_CUSTOMERS_PER_TRIP,
            BUSINESS_DAY_CUTOFF_TIME,
            ORDER_RECURRING_LEAD_DAYS,
            TRACKING_LINK_EXPIRE_DAYS,
            SHIFT_TYPES);

    /**
     * Khoá mà đổi giá trị thì số liệu của mọi kỳ đang mở đổi theo, vì cài đặt không có ngày hiệu lực (ENG-413).
     * {@code statement.photo_link_days} không nằm đây: nó chỉ đổi hạn của đường dẫn ảnh.
     */
    private static final Set<SettingKey<?>> AFFECTS_BILLING = Set.of(
            BUSINESS_DAY_CUTOFF_TIME,
            SETTLEMENT_DEFAULT_PERIOD_TYPE,
            SETTLEMENT_DEFAULT_ASSIGNMENT_RULE,
            EDIT_APPROVAL_THRESHOLD_PCT,
            ODOMETER_DEVIATION_PCT);

    private static final Map<String, SettingKey<?>> BY_KEY =
            ALL.stream().collect(Collectors.toUnmodifiableMap(SettingKey::key, Function.identity()));

    private final String key;
    private final ValueType type;
    private final T defaultValue;
    private final @Nullable Integer min;
    private final @Nullable Integer max;
    private final List<String> allowedValues;

    private SettingKey(
            String key,
            ValueType type,
            T defaultValue,
            @Nullable Integer min,
            @Nullable Integer max,
            List<String> allowedValues) {
        this.key = key;
        this.type = type;
        this.defaultValue = defaultValue;
        this.min = min;
        this.max = max;
        this.allowedValues = List.copyOf(allowedValues);
    }

    private static SettingKey<Integer> integer(String key, int defaultValue, int min, int max) {
        return new SettingKey<>(key, ValueType.INTEGER, defaultValue, min, max, List.of());
    }

    public static List<SettingKey<?>> all() {
        return ALL;
    }

    public static Optional<SettingKey<?>> find(String key) {
        return Optional.ofNullable(BY_KEY.get(key));
    }

    public String key() {
        return key;
    }

    public boolean affectsBilling() {
        return AFFECTS_BILLING.contains(this);
    }

    public ValueType type() {
        return type;
    }

    public T defaultValue() {
        return defaultValue;
    }

    public @Nullable Integer min() {
        return min;
    }

    public @Nullable Integer max() {
        return max;
    }

    public List<String> allowedValues() {
        return allowedValues;
    }
}
