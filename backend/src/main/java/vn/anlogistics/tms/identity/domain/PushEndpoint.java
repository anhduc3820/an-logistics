package vn.anlogistics.tms.identity.domain;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Địa chỉ đăng ký đẩy do máy khách gửi lên, máy chủ sẽ gọi tới đó: chỉ nhận HTTPS tới một tên miền công khai, để
 * không bị lợi dụng gọi vào mạng nội bộ.
 */
public final class PushEndpoint {

    private static final Pattern IPV4 = Pattern.compile("[0-9.]+");

    private PushEndpoint() {}

    public static boolean isAcceptable(String endpoint) {
        URI uri;
        try {
            uri = new URI(endpoint);
        } catch (URISyntaxException e) {
            return false;
        }
        String host = uri.getHost();
        if (!"https".equalsIgnoreCase(uri.getScheme()) || host == null) {
            return false;
        }
        String name = host.toLowerCase(Locale.ROOT);
        return name.contains(".")
                && !name.startsWith("[")
                && !name.endsWith(".")
                && !IPV4.matcher(name).matches()
                && !name.endsWith(".localhost")
                && !name.endsWith(".local")
                && !name.endsWith(".internal");
    }
}
