package vn.anlogistics.tms.masterdata.domain;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/** Kiểm tra cấu hình thông báo email của khách hàng (PLT-07, Đ-47, Đ-54). */
public final class NotificationSettingsPolicy {

    public static final int MAX_EMAILS = 5;
    public static final Set<String> EVENTS = Set.of("PICKED_UP", "DELIVERED", "DELIVERY_FAILED", "STATEMENT_READY");

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s,;<>]+@[^@\\s,;<>]+\\.[^@\\s,;<>]{2,}$");
    private static final int MAX_EMAIL_LENGTH = 120;

    private NotificationSettingsPolicy() {}

    /** Giá trị đã chuẩn hoá: email viết thường, bỏ trùng, giữ thứ tự; sự việc bỏ trùng. */
    public record Normalized(List<String> emails, List<String> events) {}

    public static Normalized normalize(boolean emailEnabled, List<String> emails, List<String> events) {
        var violations = new ArrayList<FieldViolation>();
        var cleanEmails = new LinkedHashSet<String>();
        for (String raw : emails) {
            var email = raw.trim().toLowerCase(Locale.ROOT);
            if (email.length() > MAX_EMAIL_LENGTH || !EMAIL.matcher(email).matches()) {
                violations.add(new FieldViolation("emails", "INVALID_EMAIL", "Địa chỉ email không hợp lệ"));
                break;
            }
            cleanEmails.add(email);
        }
        if (cleanEmails.size() > MAX_EMAILS) {
            violations.add(new FieldViolation("emails", "TOO_MANY", "Tối đa " + MAX_EMAILS + " địa chỉ email"));
        }
        var cleanEvents = new LinkedHashSet<String>();
        for (String event : events) {
            if (!EVENTS.contains(event)) {
                violations.add(new FieldViolation("events", "INVALID_EVENT", "Sự việc không hợp lệ"));
                break;
            }
            cleanEvents.add(event);
        }
        if (emailEnabled && cleanEmails.isEmpty()) {
            violations.add(new FieldViolation("emails", "REQUIRED", "Bật email thì cần ít nhất một địa chỉ"));
        }
        if (!violations.isEmpty()) {
            throw new BusinessRuleViolation(ErrorCode.VALIDATION_FAILED, violations);
        }
        return new Normalized(List.copyOf(cleanEmails), List.copyOf(cleanEvents));
    }
}
