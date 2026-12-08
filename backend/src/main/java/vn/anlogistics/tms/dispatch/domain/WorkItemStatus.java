package vn.anlogistics.tms.dispatch.domain;

/** Vòng đời việc cần xử lý: mở, có người nhận, đóng. Đã đóng thì không mở lại; đóng được cả khi chưa ai nhận. */
public enum WorkItemStatus {
    OPEN,
    IN_PROGRESS,
    CLOSED;

    public boolean isActive() {
        return this != CLOSED;
    }
}
