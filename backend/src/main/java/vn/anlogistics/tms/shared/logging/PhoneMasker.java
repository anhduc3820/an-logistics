package vn.anlogistics.tms.shared.logging;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Che số điện thoại di động Việt Nam trong chuỗi log thành {@code +84****5678} (tab 7 § Bảo mật ứng dụng). Nhận dạng
 * {@code +84…} hoặc {@code 0…}, 9 chữ số sau đầu số, đầu số mạng 3/5/7/8/9, cho phép dấu cách, chấm, gạch giữa các
 * chữ số. Không che chuỗi số dính vào chữ, số thập phân, mã có gạch nối (UUID, mã đơn) hay chuỗi 84… không có dấu +.
 */
public final class PhoneMasker {

    private static final Pattern PHONE =
            Pattern.compile("(?<![\\w.+-])(?:\\+84|0)[ .-]?([35789](?:[ .-]?\\d){8})(?!\\w|[ .-]\\d)");

    private PhoneMasker() {}

    public static String mask(String text) {
        Matcher matcher = PHONE.matcher(text);
        if (!matcher.find()) {
            return text;
        }
        return matcher.replaceAll(m -> {
            var digits = m.group(1).replaceAll("\\D", "");
            return "+84****" + digits.substring(digits.length() - 4);
        });
    }
}
