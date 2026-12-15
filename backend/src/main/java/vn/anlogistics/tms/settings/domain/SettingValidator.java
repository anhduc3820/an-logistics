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

    private static final int MAX_SHIFT_TYPES = 6;
    private static final int MAX_BREAK_MINUTES = 480;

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
            case OBJECT_LIST -> validateShiftTypes(key, raw);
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

    /** {@code shift.types}: 1..6 kiểu ca, mã duy nhất, giờ {@code HH:mm}, nghỉ 0..480 phút. */
    private static List<java.util.Map<String, Object>> validateShiftTypes(SettingKey<?> key, Object raw) {
        if (!(raw instanceof List<?> list) || list.isEmpty() || list.size() > MAX_SHIFT_TYPES) {
            throw violation(key.key(), "INVALID_TYPE", "Phải có từ 1 đến " + MAX_SHIFT_TYPES + " kiểu ca");
        }
        var result = new ArrayList<java.util.Map<String, Object>>(list.size());
        var codes = new java.util.HashSet<String>();
        for (var item : list) {
            if (!(item instanceof java.util.Map<?, ?> map)
                    || !(map.get("code") instanceof String code)
                    || code.isBlank()
                    || code.length() > 20) {
                throw violation(key.key(), "INVALID_SHIFT_TYPE", "Mỗi kiểu ca cần mã (tối đa 20 ký tự)");
            }
            if (!codes.add(code.trim())) {
                throw violation(key.key(), "DUPLICATE_CODE", "Mã kiểu ca trùng: " + code);
            }
            result.add(java.util.Map.of(
                    "code",
                    code.trim(),
                    "start",
                    timeOfDay(key, map.get("start")),
                    "end",
                    timeOfDay(key, map.get("end")),
                    "breakMinutes",
                    breakMinutes(key, map.get("breakMinutes"))));
        }
        return List.copyOf(result);
    }

    private static String timeOfDay(SettingKey<?> key, Object value) {
        if (!(value instanceof String s) || !TIME_OF_DAY.matcher(s.trim()).matches()) {
            throw violation(key.key(), "INVALID_TIME", "Giờ phải có dạng HH:mm");
        }
        return s.trim();
    }

    private static int breakMinutes(SettingKey<?> key, Object value) {
        if (!(value instanceof Number n)
                || n instanceof Double
                || n instanceof Float
                || n.intValue() < 0
                || n.intValue() > MAX_BREAK_MINUTES) {
            throw violation(key.key(), "OUT_OF_RANGE", "Giờ nghỉ phải là số phút từ 0 đến " + MAX_BREAK_MINUTES);
        }
        return n.intValue();
    }

    private static BusinessRuleViolation violation(String field, String code, String message) {
        return new BusinessRuleViolation(
                ErrorCode.VALIDATION_FAILED, List.of(new FieldViolation(field, code, message)));
    }
}
