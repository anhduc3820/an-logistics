package vn.anlogistics.tms.shared;

/** Tên hành động chuẩn trong {@code audit.audit_log} cho truy cập dữ liệu cá nhân (tab 7 § Dữ liệu cá nhân, P04-T02). */
public final class AuditActions {

    public static final String PERSONAL_DATA_VIEWED = "PERSONAL_DATA_VIEWED";
    public static final String PERSONAL_DATA_EXPORTED = "PERSONAL_DATA_EXPORTED";

    private AuditActions() {}
}
