package vn.anlogistics.tms.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import vn.anlogistics.tms.IntegrationTestBase;
import vn.anlogistics.tms.identity.application.ChangeRolePermissionsUseCase;
import vn.anlogistics.tms.identity.application.PolicyVersionCheck;
import vn.anlogistics.tms.identity.infrastructure.PolicyReloader;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.PermissionChecker;

/** Sau commit phát phiên bản mới lên Redis; rollback không phát; việc so phiên bản bắt thay đổi từ nơi khác (ADR-21). */
@TestPropertySource(properties = "tms.authz.version-check-interval=PT1H") // chỉ kiểm thử gọi việc so phiên bản
class PolicySyncIT extends IntegrationTestBase {

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TransactionTemplate tx;

    @Autowired
    RedisConnectionFactory connections;

    @Autowired
    RedisMessageListenerContainer applicationListener;

    @Autowired
    PolicyReloader reloader;

    @Autowired
    PolicyVersionCheck versionCheck;

    @Autowired
    PermissionChecker checker;

    @Autowired
    ChangeRolePermissionsUseCase changeRole;

    final CopyOnWriteArrayList<String> messages = new CopyOnWriteArrayList<>();
    RedisMessageListenerContainer listener;
    UUID company;
    UUID admin;
    UUID driver;
    UUID driverRole;

    @BeforeEach
    void prepare() {
        company = jdbc.sql("select id from shared.companies where code = 'ANL'")
                .query(UUID.class)
                .single();
        admin = TestAccounts.create(jdbc, reloader, company, "ADMIN");
        driver = TestAccounts.create(jdbc, reloader, company, "DRIVER");
        driverRole = jdbc.sql("select id from identity.roles where company_id = :c and code = 'DRIVER'")
                .param("c", company)
                .query(UUID.class)
                .single();
        TestAccounts.login(admin, company, "ADMIN");
        listener = new RedisMessageListenerContainer();
        listener.setConnectionFactory(connections);
        MessageListener record =
                (message, pattern) -> messages.add(new String(message.getBody(), StandardCharsets.UTF_8));
        listener.addMessageListener(record, ChannelTopic.of("tms:local:authz:policy-changed"));
        listener.afterPropertiesSet();
        listener.start();
        await().atMost(Duration.ofSeconds(10)).until(listener::isListening);
    }

    @AfterEach
    void restore() throws Exception {
        listener.destroy();
        change(Set.of("driver.self"));
        SecurityContextHolder.clearContext();
    }

    private void change(Set<String> permissions) {
        long version = jdbc.sql("select version from identity.roles where id = :id")
                .param("id", driverRole)
                .query(Long.class)
                .single();
        changeRole.handle(new ChangeRolePermissionsUseCase.Command(driverRole, permissions, version));
    }

    private long policyVersion() {
        return jdbc.sql("select version from identity.authz_policy_version where id = 1")
                .query(Long.class)
                .single();
    }

    /** Ứng dụng thật đã đăng ký kênh nhờ ListenerContainerStarter. */
    @Test
    void applicationSubscribesToThePolicyChannel() {
        await().atMost(Duration.ofSeconds(10)).until(applicationListener::isListening);
    }

    @Test
    void publishesNewVersionAfterCommit() {
        change(Set.of("driver.self", "map.view"));

        var expected = "\"version\":" + policyVersion();
        await().atMost(Duration.ofSeconds(5))
                .until(() -> messages.stream().anyMatch(m -> m.contains(expected) && m.contains("instanceId")));
    }

    @Test
    void nothingPublishedOnRollback() {
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
                    change(Set.of("driver.self", "map.view"));
                    throw new IllegalStateException("later step failed");
                }))
                .isInstanceOf(IllegalStateException.class);

        await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(3)).until(messages::isEmpty);
    }

    @Test
    void versionCheckReloadsAfterAChangeMadeElsewhere() {
        var actor = new Actor(driver, company, Set.of("DRIVER"));
        tx.executeWithoutResult(status -> {
            jdbc.sql("insert into identity.casbin_rule (ptype, v0, v1, v2) values ('p', 'DRIVER', :c, 'map.view')")
                    .param("c", company.toString())
                    .update();
            jdbc.sql("update identity.authz_policy_version set version = version + 1 where id = 1")
                    .update();
        });
        assertThat(checker.isAllowed(actor, Permission.MAP_VIEW)).isFalse(); // không có tin nào được phát

        try {
            SecurityContextHolder.clearContext(); // việc nền: không ai đăng nhập, chạy dưới Actor.system()
            versionCheck.run();

            assertThat(checker.isAllowed(actor, Permission.MAP_VIEW)).isTrue();
        } finally {
            TestAccounts.login(admin, company, "ADMIN");
            change(Set.of("driver.self"));
        }
    }

    @Test
    void usersCannotRunTheVersionCheck() {
        assertThatThrownBy(versionCheck::run).isInstanceOf(AccessDeniedException.class);
    }
}
