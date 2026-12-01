package vn.anlogistics.tms.identity.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.core.io.ClassPathResource;
import org.yaml.snakeyaml.Yaml;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.security.Permission;

/**
 * Ma trận 5 vai trò × 32 quyền (tab 7, Đ-11; báo cáo công nghệ § 3.5): dữ liệu khởi tạo trong file {@code R__} nạp vào
 * enforcer phải cho đúng kết quả của {@code authz/permission-matrix.yaml}, file chép tay từ bảng tab 7, để hai nguồn
 * kiểm chéo nhau. Chạy không cần cơ sở dữ liệu; {@code IdentitySeedIT} so thêm dữ liệu thật.
 */
class PermissionMatrixTest {

    static final List<String> ROLES = List.of("ADMIN", "DISPATCHER", "ACCOUNTANT", "DIRECTOR", "DRIVER");
    static final UUID COMPANY = UUID.randomUUID();
    static final Map<String, UUID> USERS = new LinkedHashMap<>();
    static final Map<String, List<String>> MATRIX = matrix();
    static final CasbinPermissionChecker CHECKER = checkerFromSeed();

    private static Map<String, List<String>> matrix() {
        try (InputStream in = new ClassPathResource("authz/permission-matrix.yaml").getInputStream()) {
            return new Yaml().load(in);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static CasbinPermissionChecker checkerFromSeed() {
        var rows = new ArrayList<PolicyRow>();
        var grant = Pattern.compile("\\('([A-Z]+)','([a-z_.]+)'\\)").matcher(grantsBlock());
        while (grant.find()) {
            rows.add(new PolicyRow("p", List.of(grant.group(1), COMPANY.toString(), grant.group(2))));
        }
        for (var role : ROLES) {
            var user = USERS.computeIfAbsent(role, r -> UUID.randomUUID());
            rows.add(new PolicyRow("g", List.of(user.toString(), role, COMPANY.toString())));
        }
        var adapter = new CasbinPolicyAdapter();
        var enforcer = CasbinConfig.newEnforcer(adapter);
        var reloader = new PolicyReloader(
                new PolicySource() {
                    @Override
                    public long currentVersion() {
                        return 1;
                    }

                    @Override
                    public List<PolicyRow> fetch() {
                        return rows;
                    }
                },
                adapter,
                enforcer);
        reloader.reload();
        return new CasbinPermissionChecker(enforcer, reloader);
    }

    private static String grantsBlock() {
        try {
            var sql = new ClassPathResource("db/migration/R__zz_identity_default_roles.sql")
                    .getContentAsString(StandardCharsets.UTF_8)
                    .replace("\r\n", "\n");
            return sql.substring(sql.indexOf("-- grants:begin\n"), sql.indexOf("-- grants:end\n"));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    static Stream<Arguments> cells() {
        return ROLES.stream().flatMap(role -> Arrays.stream(Permission.values()).map(p -> Arguments.of(role, p)));
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("cells")
    void seedMatchesTab7(String role, Permission permission) {
        var actor = new Actor(USERS.get(role), COMPANY, Set.of(role));
        assertThat(CHECKER.isAllowed(actor, permission))
                .isEqualTo(MATRIX.get(permission.code()).contains(role));
    }

    /** Biểu thức đọc khối grants không được lặng lẽ bỏ dòng nào: đúng bằng số ô được cấp trong bảng. */
    @Test
    void everyGrantOfTheSeedIsRead() {
        long granted = MATRIX.values().stream().mapToLong(List::size).sum();
        var pairs = Pattern.compile("\\('([A-Z]+)','([a-z_.]+)'\\)").matcher(grantsBlock());
        assertThat(pairs.results().count()).isEqualTo(granted).isEqualTo(64);
        assertThat(grantsBlock().chars().filter(c -> c == '(').count()).isEqualTo(64);
    }

    @Test
    void matrixCoversExactlyThe32Permissions() {
        assertThat(MATRIX.keySet())
                .containsExactlyInAnyOrderElementsOf(
                        Arrays.stream(Permission.values()).map(Permission::code).toList());
        assertThat(MATRIX.values()).allSatisfy(roles -> assertThat(ROLES).containsAll(roles));
        assertThat(cells().count()).isEqualTo(160);
    }
}
