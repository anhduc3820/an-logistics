package vn.anlogistics.tms.identity.domain;

import java.util.regex.Pattern;

/** Mã thiết bị APNs do vỏ iOS gửi lên: chuỗi thập lục phân, nay 32 byte nhưng Apple không cam kết độ dài (Đ-55). */
public final class ApnsToken {

    private static final Pattern HEX = Pattern.compile("[0-9a-fA-F]{64,200}");

    private ApnsToken() {}

    public static boolean isAcceptable(String token) {
        return HEX.matcher(token).matches();
    }
}
