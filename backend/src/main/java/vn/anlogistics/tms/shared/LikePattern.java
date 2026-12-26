package vn.anlogistics.tms.shared;

/** Mẫu cho {@code ilike} từ chữ người dùng gõ. */
public final class LikePattern {

    private LikePattern() {}

    /** Chứa đúng đoạn chữ đã gõ: {@code %}, {@code _} và {@code \} là ký tự thường (Đ-77). */
    public static String contains(String text) {
        return "%" + text.trim().replaceAll("([\\\\%_])", "\\\\$1") + "%";
    }
}
