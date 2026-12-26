package vn.anlogistics.tms.dispatch.domain;

/** Trường được phép sửa sau khi chuyến hoàn thành ({@code dispatch.corrections.field}; BR-22, Đ-05). */
public enum CorrectionField {
    ODOMETER_START(false, "Km đầu"),
    ODOMETER_END(false, "Km cuối"),
    ARRIVED_AT(true, "Giờ đến điểm"),
    WORK_STARTED_AT(true, "Giờ bắt đầu bốc/dỡ"),
    DONE_AT(true, "Giờ hoàn thành"),
    DEPARTED_AT(true, "Giờ rời điểm"),
    HANDLED_BY(true, "Người bốc xếp");

    private final boolean stopScoped;
    private final String label;

    CorrectionField(boolean stopScoped, String label) {
        this.stopScoped = stopScoped;
        this.label = label;
    }

    /** Tên trường cho người đọc, giống nhãn {@code CORRECTION_FIELD} ở {@code packages/domain}. */
    public String label() {
        return label;
    }

    public boolean isStopScoped() {
        return stopScoped;
    }
}
