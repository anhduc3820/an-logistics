package vn.anlogistics.tms.shared;

import java.util.UUID;

/**
 * Khoá cache Redis {@code tms:{env}:cache:{tên}::{companyId}:{khoá}}; danh mục toàn hệ thống dùng {@code global} thay
 * cho companyId (ADR-20, báo cáo công nghệ § 2.7). Không cache dữ liệu cá nhân hay dữ liệu thay đổi liên tục.
 */
public final class CacheKeys {

    private CacheKeys() {}

    public static String company(UUID companyId, Object key) {
        return companyId + ":" + key;
    }

    public static String global(Object key) {
        return "global:" + key;
    }

    public static String prefix(String env, String cacheName) {
        return "tms:" + env + ":cache:" + cacheName + "::";
    }
}
