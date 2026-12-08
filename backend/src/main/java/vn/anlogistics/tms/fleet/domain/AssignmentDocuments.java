package vn.anlogistics.tms.fleet.domain;

import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Giấy tờ xe bắt buộc khi gán (BR-07, BR-21, Đ-38): thiếu hẳn bản ghi cũng chặn. Hàm thuần. */
public final class AssignmentDocuments {

    public record Type(
            String code,
            String name,
            String ownerType,
            boolean hasExpiry,
            boolean blocksAssignment,
            List<String> appliesToKinds,
            boolean archived) {}

    public record Doc(String docType, @Nullable LocalDate expiresOn) {}

    private AssignmentDocuments() {}

    /** Tên các loại giấy không có bản nào còn hạn đến {@code lastDay}. */
    public static List<String> missing(String vehicleKind, List<Type> types, List<Doc> docs, LocalDate lastDay) {
        return types.stream()
                .filter(t -> t.ownerType().equals("VEHICLE") && !t.archived() && t.hasExpiry() && t.blocksAssignment())
                .filter(t -> t.appliesToKinds().isEmpty() || t.appliesToKinds().contains(vehicleKind))
                .filter(t ->
                        docs.stream().noneMatch(d -> d.docType().equals(t.code()) && covers(d.expiresOn(), lastDay)))
                .map(Type::name)
                .toList();
    }

    private static boolean covers(@Nullable LocalDate expiresOn, LocalDate lastDay) {
        return expiresOn != null && !expiresOn.isBefore(lastDay);
    }
}
