package vn.anlogistics.tms;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * Mã HTTP chấp nhận của một endpoint theo {@code x-permission} và người gọi (tab 7 § Quyền: đúng quyền thì được, thiếu
 * quyền thì 403; chưa đăng nhập 401). Tham số đường dẫn trong kiểm thử là UUID ngẫu nhiên nên người đủ quyền có thể
 * nhận 404.
 */
final class EndpointExpectation {

    private static final Set<Integer> SUCCESS = Set.of(200, 201, 202, 204);

    private EndpointExpectation() {}

    /**
     * @param role mã vai trò của người gọi; {@code null} là chưa đăng nhập
     * @param matrix mã quyền → các vai trò có quyền (authz/permission-matrix.yaml)
     */
    static Set<Integer> of(
            @Nullable Object xPermission,
            @Nullable String role,
            Map<String, List<String>> matrix,
            boolean hasPathParameter) {
        var allowed = new HashSet<>(SUCCESS);
        if (hasPathParameter) {
            allowed.add(404);
        }
        if ("public".equals(xPermission)) {
            allowed.add(429);
            return allowed;
        }
        if ("authenticated".equals(xPermission)) {
            return role == null ? Set.of(401) : allowed;
        }
        if (!(xPermission instanceof Map<?, ?> required)
                || required.isEmpty()
                || !Set.of("allOf", "anyOf").containsAll(required.keySet())) {
            throw new AssertionError("x-permission thiếu hoặc sai dạng: " + xPermission);
        }
        var allOf = codes(required, "allOf", matrix);
        var anyOf = codes(required, "anyOf", matrix);
        if (role == null) {
            return Set.of(401);
        }
        boolean permitted = allOf.stream().allMatch(code -> matrix.get(code).contains(role))
                && (anyOf.isEmpty()
                        || anyOf.stream().anyMatch(code -> matrix.get(code).contains(role)));
        return permitted ? allowed : Set.of(403);
    }

    /** Khoá vắng mặt thì không đòi gì; khoá có mặt thì phải là danh sách mã quyền không rỗng. */
    private static List<String> codes(Map<?, ?> required, String key, Map<String, List<String>> matrix) {
        if (!required.containsKey(key)) {
            return List.of();
        }
        if (!(required.get(key) instanceof List<?> list) || list.isEmpty()) {
            throw new AssertionError("x-permission sai dạng: " + required);
        }
        return list.stream()
                .flatMap(code -> {
                    if (!(code instanceof String text) || !matrix.containsKey(text)) {
                        throw new AssertionError("x-permission nêu quyền không có trong ma trận: " + code);
                    }
                    return Stream.of(text);
                })
                .toList();
    }
}
