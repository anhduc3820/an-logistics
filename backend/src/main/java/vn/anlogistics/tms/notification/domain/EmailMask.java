package vn.anlogistics.tms.notification.domain;

/** Che địa chỉ email để ghi log và trả cho giao diện: giữ ký tự đầu và tên miền (tab 6, tab 7). */
public final class EmailMask {

    private EmailMask() {}

    public static String mask(String email) {
        int at = email.indexOf('@');
        if (at <= 0) {
            return "***";
        }
        return email.charAt(0) + "***" + email.substring(at);
    }
}
