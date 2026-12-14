package vn.anlogistics.tms.settings.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import vn.anlogistics.tms.settings.SettingKey;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FieldViolation;

/** Kiểm tra kiểu và giới hạn giá trị của các khoá cài đặt (PLT-05, Đ-12). */
public final class SettingValidator {

    private static final Pattern SEMVER = Pattern.compile("^\\d+\\.\\d+\\.\\d+$");

    private static final Pattern TIME_OF_DAY = Pattern.compile("^([01]\\d|2[0-3]):[0-5]\\d$");

    private SettingValidator() {}

    public static Object validateAndNormalize(SettingKey<?> key, Object raw) {
        if (raw == null) {
            throw violation(key.key(), "VALUE_REQUIRED", "Giá trị cài đặt không được để trống");
        }
        return switch (key.type()) {
            case INTEGER -> validateInteger(key, raw);
            case BOOLEAN -> validateBoolean(key, raw);
            case STRING -> validateString(key, raw);
            case ENUM -> validateEnum(key, raw);
            case INTEGER_LIST -> validateIntegerList(key, raw);
            case UUID_LIST -> validateUuidList(key, raw);
        };
    }

    private static Integer validateInteger(SettingKey<?> key, Object raw) {
        if (!(raw instanceof Number num) || num instanceof Double || num instanceof Float) {
            throw violation(key.key(), "INVALID_TYPE", "Giá trị phải là số nguyên");
        }
        int val = num.intValue();
        if ((key.min() != null && val < key.min()) || (key.max() != null && val > key.max())) {
            throw violation(key.key(), "OUT_OF_RANGE", "Giá trị phải nằm trong khoảng " + key.min() + ".." + key.max());
        }
        return val;
    }

    private static Boolean validateBoolean(SettingKey<?> key, Object raw) {
        if (!(raw instanceof Boolean b)) {
            throw violation(key.key(), "INVALID_TYPE", "Giá trị phải là kiểu đúng/sai");
        }
        return b;
    }

    private static String validateString(SettingKey<?> key, Object raw) {
        if (!(raw instanceof String s)) {
            throw violation(key.key(), "INVALID_TYPE", "Giá trị phải là chuỗi");
        }
        var trimmed = s.trim();
        if (SettingKey.DRIVER_MIN_APP_VERSION.key().equals(key.key())
                && !SEMVER.matcher(trimmed).matches()) {
            throw violation(key.key(), "INVALID_SEMVER", "Phiên bản ứng dụng phải có dạng X.Y.Z");
        }
        if (SettingKey.BUSINESS_DAY_CUTOFF_TIME.key().equals(key.key())
                && !TIME_OF_DAY.matcher(trimmed).matches()) {
            throw violation(key.key(), "INVALID_TIME", "Giờ phải có dạng HH:mm");
        }
        if (key.max() != null && trimmed.length() > key.max()) {
            throw violation(key.key(), "TOO_LONG", "Chuỗi vượt quá " + key.max() + " ký tự");
        }
        return trimmed;
    }

    private static String validateEnum(SettingKey<?> key, Object raw) {
        if (!(raw instanceof String s) || !key.allowedValues().contains(s)) {
            throw violation(key.key(), "INVALID_ENUM", "Giá trị phải thuộc " + String.join(", ", key.allowedValues()));
        }
        return s;
    }

    private static List<Integer> validateIntegerList(SettingKey<?> key, Object raw) {
        if (!(raw instanceof List<?> list)) {
            throw violation(key.key(), "INVALID_TYPE", "Giá trị phải là danh sách số nguyên");
        }
        var result = new ArrayList<Integer>(list.size());
        for (var item : list) {
            result.add(validateInteger(key, item));
        }
        return List.copyOf(result);
    }

    private static List<String> validateUuidList(SettingKey<?> key, Object raw) {
        if (!(raw instanceof List<?> list)) {
            throw violation(key.key(), "INVALID_TYPE", "Giá trị phải là danh sách UUID");
        }
        var result = new ArrayList<String>(list.size());
        for (var item : list) {
            if (!(item instanceof String s)) {
                throw violation(key.key(), "INVALID_UUID", "Phần tử phải là chuỗi UUID hợp lệ");
            }
            try {
                result.add(UUID.fromString(s).toString());
            } catch (IllegalArgumentException ex) {
                throw violation(key.key(), "INVALID_UUID", "UUID không hợp lệ: " + s);
            }
        }
        return List.copyOf(result);
    }

    private static BusinessRuleViolation violation(String field, String code, String message) {
        return new BusinessRuleViolation(
                ErrorCode.VALIDATION_FAILED, List.of(new FieldViolation(field, code, message)));
    }
}
