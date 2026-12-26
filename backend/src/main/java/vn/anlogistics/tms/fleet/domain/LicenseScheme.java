package vn.anlogistics.tms.fleet.domain;

import java.util.List;
import java.util.Set;

/**
 * Chế độ phân hạng GPLX (Đ-14): trước 01/01/2025 theo trọng tải; từ 01/01/2025 theo khối lượng toàn bộ. Danh sách hạng
 * là toàn bộ hạng luật định, rộng hơn bảng {@code license_class_rules} (chỉ hạng lái được xe tải), vì một bằng thường
 * ghi kèm hạng khác (Đ-76).
 */
public enum LicenseScheme {
    /** Thông tư 12/2017/TT-BGTVT, Điều 16. */
    LEGACY_2017(Set.of("A1", "A2", "A3", "A4", "B1", "B11", "B2", "C", "D", "E", "FB2", "FC", "FD", "FE")),
    /** Luật 36/2024/QH15, Điều 57. */
    LAW_2024(Set.of("A1", "A", "B1", "B", "C1", "C", "D1", "D2", "D", "BE", "C1E", "CE", "D1E", "D2E", "DE"));

    private final Set<String> classes;

    LicenseScheme(Set<String> classes) {
        this.classes = classes;
    }

    /** Các hạng không có trong chế độ này, giữ thứ tự nhập. */
    public List<String> unknown(List<String> licenseClasses) {
        return licenseClasses.stream().filter(c -> !classes.contains(c)).toList();
    }
}
