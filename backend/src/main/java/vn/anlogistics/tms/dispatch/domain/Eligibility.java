package vn.anlogistics.tms.dispatch.domain;

import java.util.List;

/** Kết quả kiểm một xe hoặc một tài xế cho một chuyến (DSP-02). Mã ở tab 4 § Mã lỗi. */
public sealed interface Eligibility {

    /** Lý do chặn (BR-07, BR-08). */
    default List<String> reasons() {
        return List.of();
    }

    /** Cảnh báo điều phối phải xác nhận (BR-09). */
    default List<String> warnings() {
        return List.of();
    }

    record Eligible() implements Eligibility {}

    record NeedsAcknowledgement(List<String> warnings) implements Eligibility {}

    record Rejected(List<String> reasons, List<String> warnings) implements Eligibility {}

    static Eligibility of(List<String> reasons, List<String> warnings) {
        if (!reasons.isEmpty()) {
            return new Rejected(List.copyOf(reasons), List.copyOf(warnings));
        }
        return warnings.isEmpty() ? new Eligible() : new NeedsAcknowledgement(List.copyOf(warnings));
    }
}
