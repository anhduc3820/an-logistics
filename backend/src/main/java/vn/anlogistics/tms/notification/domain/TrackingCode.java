package vn.anlogistics.tms.notification.domain;

import java.security.SecureRandom;

/** Mã ngẫu nhiên của đường dẫn theo dõi {@code /t/{code}}: base62, 22 ký tự (> 128 bit entropy; Đ-47, Đ-25). */
public final class TrackingCode {

    public static final int LENGTH = 22;
    private static final String ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";

    private TrackingCode() {}

    public static String generate(SecureRandom random) {
        var sb = new StringBuilder(LENGTH);
        for (int i = 0; i < LENGTH; i++) {
            sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }

    /** Mã sai định dạng bị loại ngay, không chạm cơ sở dữ liệu. */
    public static boolean isWellFormed(String code) {
        if (code.length() != LENGTH) {
            return false;
        }
        for (int i = 0; i < code.length(); i++) {
            if (ALPHABET.indexOf(code.charAt(i)) < 0) {
                return false;
            }
        }
        return true;
    }
}
