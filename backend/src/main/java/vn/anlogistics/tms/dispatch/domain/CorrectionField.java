package vn.anlogistics.tms.dispatch.domain;

/** Trường được phép sửa sau khi chuyến hoàn thành ({@code dispatch.corrections.field}; BR-22, Đ-05). */
public enum CorrectionField {
    ODOMETER_START(false),
    ODOMETER_END(false),
    ARRIVED_AT(true),
    WORK_STARTED_AT(true),
    DONE_AT(true),
    DEPARTED_AT(true),
    HANDLED_BY(true);

    private final boolean stopScoped;

    CorrectionField(boolean stopScoped) {
        this.stopScoped = stopScoped;
    }

    public boolean isStopScoped() {
        return stopScoped;
    }
}
