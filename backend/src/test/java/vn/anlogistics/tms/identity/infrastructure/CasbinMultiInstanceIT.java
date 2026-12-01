package vn.anlogistics.tms.identity.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.io.IOException;
import java.net.ServerSocket;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.casbin.jcasbin.main.SyncedEnforcer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.json.JsonMapper;
import vn.anlogistics.tms.IntegrationTestBase;
import vn.anlogistics.tms.identity.TestAccounts;
import vn.anlogistics.tms.identity.application.ChangeRolePermissionsUseCase;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.security.Permission;
import vn.anlogistics.tms.shared.security.PermissionChecker;

/**
 * Bốn ca nhiều máy chủ của ADR-21 (báo cáo công nghệ § 3.5 mục 3). Máy A là ứng dụng; máy B dựng tay trên cùng
 * PostgreSQL: enforcer, bộ nạp, watcher và việc so phiên bản riêng, chu kỳ rút ngắn hoặc kéo dài để biết B bắt kịp
 * nhờ đường nào.
 */
class CasbinMultiInstanceIT extends IntegrationTestBase {

    /** Đếm số lần nạp dòng chính sách, để biết máy B đã nạp vì đường nào. */
    static final class CountingSource implements PolicySource {
        final AtomicInteger fetches = new AtomicInteger();
        private final PolicySource delegate;

        CountingSource(PolicySource delegate) {
            this.delegate = delegate;
        }

        @Override
        public long currentVersion() {
            return delegate.currentVersion();
        }

        @Override
        public List<PolicyRow> fetch() {
            var rows = delegate.fetch();
            fetches.incrementAndGet();
            return rows;
        }
    }

    /** Một máy chủ thứ hai: chỉ chia sẻ cơ sở dữ liệu và Redis. */
    static final class Instance implements AutoCloseable {
        final SyncedEnforcer enforcer;
        final RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        final ScheduledExecutorService versionCheck = Executors.newSingleThreadScheduledExecutor();
        final LettuceConnectionFactory connections;
        final CountingSource source;
        private final PolicyReloader reloader;
        private final Duration checkInterval;

        /** Dựng máy; gọi {@link #start()} để bắt đầu nghe. {@code env} phải trùng máy A thì mới chung kênh. */
        Instance(DataSource database, String redisHost, int redisPort, Duration checkInterval, String env) {
            this.checkInterval = checkInterval;
            connections = new LettuceConnectionFactory(
                    new RedisStandaloneConfiguration(redisHost, redisPort),
                    LettuceClientConfiguration.builder()
                            .commandTimeout(Duration.ofMillis(500))
                            .build());
            connections.afterPropertiesSet();
            connections.start();
            var adapter = new CasbinPolicyAdapter();
            enforcer = CasbinConfig.newEnforcer(adapter);
            source = new CountingSource(new CasbinRuleStore(database));
            reloader = new PolicyReloader(source, adapter, enforcer);
            reloader.reload();
            container.setConnectionFactory(connections);
            container.setRecoveryInterval(1_000);
            container.setErrorHandler(error -> {});
            new RedisPolicyWatcher(
                    container,
                    new StringRedisTemplate(connections),
                    new JsonMapper(),
                    reloader,
                    env,
                    new SimpleMeterRegistry());
            container.afterPropertiesSet();
        }

        void start() {
            container.start();
            // nạp lúc dựng và nạp khi đăng ký kênh (chạy bất đồng bộ): xong cả hai mới bắt đầu ca kiểm thử
            await().atMost(Duration.ofSeconds(10)).until(() -> container.isListening() && source.fetches.get() >= 2);
            versionCheck.scheduleWithFixedDelay(
                    () -> {
                        try {
                            reloader.reloadIfStale();
                        } catch (RuntimeException ignored) {
                            // lần sau thử lại, như việc @Scheduled
                        }
                    },
                    checkInterval.toMillis(),
                    checkInterval.toMillis(),
                    TimeUnit.MILLISECONDS);
        }

        boolean allows(UUID user, UUID company, Permission permission) {
            return enforcer.enforce(user.toString(), company.toString(), permission.code());
        }

        @Override
        public void close() throws Exception {
            versionCheck.shutdownNow();
            container.destroy();
            connections.destroy();
        }
    }

    @Autowired
    JdbcClient jdbc;

    @Autowired
    DataSource dataSource;

    @Autowired
    TransactionTemplate tx;

    @Autowired
    PolicyReloader reloaderA;

    @Autowired
    PermissionChecker checkerA;

    @Autowired
    ChangeRolePermissionsUseCase changeRole;

    @Value("${tms.env}")
    String env;

    UUID company;
    UUID driver;
    UUID driverRole;
    final List<AutoCloseable> open = new ArrayList<>();

    @BeforeEach
    void prepare() {
        company = jdbc.sql("select id from shared.companies where code = 'ANL'")
                .query(UUID.class)
                .single();
        var admin = TestAccounts.create(jdbc, reloaderA, company, "ADMIN");
        driver = TestAccounts.create(jdbc, reloaderA, company, "DRIVER");
        driverRole = jdbc.sql("select id from identity.roles where company_id = :c and code = 'DRIVER'")
                .param("c", company)
                .query(UUID.class)
                .single();
        TestAccounts.login(admin, company, "ADMIN");
    }

    @AfterEach
    void restore() throws Exception {
        try {
            for (var resource : open.reversed()) {
                resource.close();
            }
        } finally {
            open.clear();
            change(Set.of("driver.self")); // cơ sở dữ liệu dùng chung: luôn trả quyền mặc định
            SecurityContextHolder.clearContext();
        }
    }

    private Instance instanceB(String host, int port, Duration checkInterval) {
        var b = new Instance(dataSource, host, port, checkInterval, env);
        open.add(b); // thêm trước khi start() để lỗi giữa chừng vẫn được đóng
        b.start();
        assertThat(b.allows(driver, company, Permission.DRIVER_SELF)).isTrue();
        assertThat(b.allows(driver, company, Permission.MAP_VIEW)).isFalse();
        return b;
    }

    private Instance instanceB(Duration checkInterval) {
        return instanceB(REDIS.getHost(), REDIS.getMappedPort(6379), checkInterval);
    }

    private void change(Set<String> permissions) {
        long version = jdbc.sql("select version from identity.roles where id = :id")
                .param("id", driverRole)
                .query(Long.class)
                .single();
        changeRole.handle(new ChangeRolePermissionsUseCase.Command(driverRole, permissions, version));
    }

    private void grantMapViewOnA() {
        change(Set.of("driver.self", "map.view"));
        assertThat(checkerA.isAllowed(new Actor(driver, company, Set.of("DRIVER")), Permission.MAP_VIEW))
                .isTrue();
    }

    @Test
    void changeOnAIsSeenByBWithinOneSecond() {
        var b = instanceB(Duration.ofHours(1)); // chỉ còn đường tin Redis

        grantMapViewOnA();

        await().atMost(Duration.ofSeconds(1)).until(() -> b.allows(driver, company, Permission.MAP_VIEW));
    }

    @Test
    void withRedisDownBCatchesUpByVersionCheck() throws Exception {
        var b = instanceB(Duration.ofSeconds(2));
        var docker = REDIS.getDockerClient();
        docker.pauseContainerCmd(REDIS.getContainerId()).exec();
        try {
            grantMapViewOnA(); // phát tin thất bại, thay đổi vẫn commit

            await().atMost(Duration.ofSeconds(60)).until(() -> b.allows(driver, company, Permission.MAP_VIEW));
        } finally {
            docker.unpauseContainerCmd(REDIS.getContainerId()).exec();
            await().atMost(Duration.ofSeconds(30))
                    .ignoreExceptions()
                    .until(() -> "PONG"
                            .equals(REDIS.execInContainer("redis-cli", "ping")
                                    .getStdout()
                                    .trim()));
        }
    }

    @Test
    void rolledBackChangeIsSeenByNobody() {
        var b = instanceB(Duration.ofSeconds(1));
        int loadsBefore = b.source.fetches.get();

        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
                    change(Set.of("driver.self", "map.view"));
                    throw new IllegalStateException("later step failed");
                }))
                .isInstanceOf(IllegalStateException.class);

        // ngay sau rollback: máy A không đổi enforcer trước commit
        assertThat(checkerA.isAllowed(new Actor(driver, company, Set.of("DRIVER")), Permission.MAP_VIEW))
                .isFalse();
        // B không nhận tin và việc so phiên bản (mỗi giây) không thấy gì mới, nên không nạp lại lần nào
        await().during(Duration.ofSeconds(3))
                .atMost(Duration.ofSeconds(6))
                .until(() -> b.source.fetches.get() == loadsBefore && !b.allows(driver, company, Permission.MAP_VIEW));
        assertThat(jdbc.sql("select count(*) from identity.casbin_rule where v0 = 'DRIVER' and v2 = 'map.view'")
                        .query(Long.class)
                        .single())
                .isZero();
    }

    @Test
    void bReloadsAsSoonAsItsRedisIsBack() throws Exception {
        int port;
        try (var socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        // Redis riêng của B, cổng cố định để khởi động lại vẫn đúng chỗ
        var redisOfB = new GenericContainer<>(DockerImageName.parse("redis:8.12.0")).withExposedPorts(6379);
        redisOfB.setPortBindings(List.of(port + ":6379"));
        redisOfB.start();
        open.add(redisOfB::stop);
        var b = instanceB(redisOfB.getHost(), port, Duration.ofHours(1));
        var docker = redisOfB.getDockerClient();

        docker.stopContainerCmd(redisOfB.getContainerId()).exec();
        grantMapViewOnA(); // B không nghe được tin này
        assertThat(b.allows(driver, company, Permission.MAP_VIEW)).isFalse();
        docker.startContainerCmd(redisOfB.getContainerId()).exec();

        await().atMost(Duration.ofSeconds(30)).until(() -> b.allows(driver, company, Permission.MAP_VIEW));
    }
}
