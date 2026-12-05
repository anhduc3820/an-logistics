package vn.anlogistics.tms.execution.domain;

import org.jspecify.annotations.Nullable;

/**
 * So sánh phiên bản ứng dụng tài xế (header {@code X-App-Version}) với tham số {@code driver.min_app_version} theo
 * SemVer {@code major.minor.patch} (Đ-03).
 */
public final class AppVersionComparator {

    private AppVersionComparator() {}

    /** Trả {@code true} khi không gửi header hoặc phiên bản >= {@code minVersion}. */
    public static boolean isSupported(@Nullable String appVersion, String minVersion) {
        if (appVersion == null || appVersion.isBlank()) {
            return true;
        }
        int[] actual = parse(appVersion);
        int[] min = parse(minVersion);
        if (actual == null) {
            return false;
        }
        if (min == null) {
            return true;
        }
        for (int i = 0; i < 3; i++) {
            if (actual[i] != min[i]) {
                return actual[i] > min[i];
            }
        }
        return true;
    }

    private static int @Nullable [] parse(String raw) {
        String cleaned = raw.trim();
        if (cleaned.startsWith("v") || cleaned.startsWith("V")) {
            cleaned = cleaned.substring(1);
        }
        int suffixIdx = cleaned.indexOf('-');
        if (suffixIdx >= 0) {
            cleaned = cleaned.substring(0, suffixIdx);
        }
        int buildIdx = cleaned.indexOf('+');
        if (buildIdx >= 0) {
            cleaned = cleaned.substring(0, buildIdx);
        }
        String[] parts = cleaned.split("\\.", -1);
        if (parts.length == 0 || parts.length > 3) {
            return null;
        }
        int[] result = new int[3];
        for (int i = 0; i < parts.length; i++) {
            if (parts[i].isEmpty()) {
                return null;
            }
            try {
                int val = Integer.parseInt(parts[i]);
                if (val < 0) {
                    return null;
                }
                result[i] = val;
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return result;
    }
}
