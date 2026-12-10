package vn.anlogistics.tms.settlement.domain;

import java.security.SecureRandom;

/** Mã ngẫu nhiên của đường dẫn ảnh {@code /p/{code}}: base62, 22 ký tự (> 128 bit entropy; Đ-05, Đ-25). */
public final class PhotoLinkCode {

    public static final int LENGTH = 22;
    private static final String ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";

    private PhotoLinkCode() {}

    public static String generate(SecureRandom random) {
        var sb = new StringBuilder(LENGTH);
        for (int i = 0; i < LENGTH; i++) {
            sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }

    /** Mã sai định dạng bị loại ngay, không chạm cơ sở dữ liệu. */
    public static boolean isWellFormed(String code) {
        if (code == null || code.length() != LENGTH) {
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
