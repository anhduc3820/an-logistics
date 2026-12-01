package vn.anlogistics.tms.shared.security;

/**
 * 32 mã quyền ở tab 7 (docs/07-bao-mat.md § Quyền). Mã chỉ kiểm theo quyền, không theo tên vai trò. Kiểm thử
 * {@code PermissionEnumMatchesTableIT} giữ enum khớp bảng {@code identity.permissions}.
 */
public enum Permission {
    USER_MANAGE("user.manage"),
    SETTINGS_MANAGE("settings.manage"),
    MASTERDATA_READ("masterdata.read"),
    MASTERDATA_WRITE("masterdata.write"),
    CONTRACT_WRITE("contract.write"),
    CARRIER_WRITE("carrier.write"),
    FLEET_READ("fleet.read"),
    FLEET_WRITE("fleet.write"),
    FLEET_STATUS("fleet.status"),
    ORDER_READ("order.read"),
    ORDER_WRITE("order.write"),
    TRIP_READ("trip.read"),
    TRIP_DISPATCH("trip.dispatch"),
    TRIP_BACKFILL("trip.backfill"),
    TRIP_EDIT_COMPLETED("trip.edit_completed"),
    EDIT_APPROVE("edit.approve"),
    WORKITEM_HANDLE("workitem.handle"),
    MAP_VIEW("map.view"),
    PAPERWORK_READ("paperwork.read"),
    PAPERWORK_OFFICE("paperwork.office"),
    STATEMENT_READ("statement.read"),
    STATEMENT_EXPORT("statement.export"),
    STATEMENT_MANAGE("statement.manage"),
    PERIOD_CLOSE("period.close"),
    PERIOD_REOPEN_REQUEST("period.reopen.request"),
    PERIOD_REOPEN_APPROVE("period.reopen.approve"),
    REPORT_READ("report.read"),
    REPORT_EXPORT("report.export"),
    AUDIT_READ("audit.read"),
    AUDIT_READ_SETTLEMENT("audit.read.settlement"),
    SOS_ESCALATION("sos.escalation"),
    DRIVER_SELF("driver.self");

    private final String code;

    Permission(String code) {
        this.code = code;
    }

    /** Mã như trong bảng {@code identity.permissions} và chính sách Casbin. */
    public String code() {
        return code;
    }
}
