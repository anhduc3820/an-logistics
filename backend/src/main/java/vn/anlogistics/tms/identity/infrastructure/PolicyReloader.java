package vn.anlogistics.tms.identity.infrastructure;

import org.casbin.jcasbin.main.SyncedEnforcer;

/**
 * Nạp lại chính sách trong bộ nhớ từ cơ sở dữ liệu và nhớ phiên bản đã nạp (ADR-21). {@code SyncedEnforcer} giữ khoá
 * ghi khi nạp, nên một lần kiểm quyền không bao giờ thấy chính sách đang nạp dở.
 */
public class PolicyReloader {

    private final PolicySource source;
    private final CasbinPolicyAdapter adapter;
    private final SyncedEnforcer enforcer;
    private volatile long loadedVersion = -1;

    PolicyReloader(PolicySource source, CasbinPolicyAdapter adapter, SyncedEnforcer enforcer) {
        this.source = source;
        this.adapter = adapter;
        this.enforcer = enforcer;
    }

    // đọc phiên bản TRƯỚC các dòng: có commit chen giữa thì chỉ nạp thừa một lần, không bao giờ sót
    public synchronized void reload() {
        long version = source.currentVersion();
        adapter.stage(source.fetch()); // lỗi cơ sở dữ liệu dừng ở đây, bộ nhớ giữ nguyên
        enforcer.loadPolicy();
        loadedVersion = version;
    }

    /** Nhận tin phiên bản mới: chỉ nạp khi mới hơn bản đang giữ. */
    public void reloadIfNewer(long version) {
        if (version > loadedVersion) {
            reload();
        }
    }

    /** So định kỳ với cơ sở dữ liệu, bù khi mất tin. */
    public void reloadIfStale() {
        if (source.currentVersion() != loadedVersion) {
            reload();
        }
    }

    public long loadedVersion() {
        return loadedVersion;
    }
}
