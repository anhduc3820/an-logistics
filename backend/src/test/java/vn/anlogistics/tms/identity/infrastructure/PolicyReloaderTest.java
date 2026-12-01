package vn.anlogistics.tms.identity.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.casbin.jcasbin.main.SyncedEnforcer;
import org.junit.jupiter.api.Test;

/** Nạp chính sách vào bộ nhớ (ADR-21, ADR-25): lỗi nguồn không xoá chính sách đang có; không bỏ sót phiên bản. */
class PolicyReloaderTest {

    static final class FakeSource implements PolicySource {
        long version = 1;
        List<PolicyRow> rows = List.of(
                new PolicyRow("p", List.of("DISPATCHER", "c1", "trip.dispatch")),
                new PolicyRow("g", List.of("u1", "DISPATCHER", "c1")));
        RuntimeException failure;
        Runnable beforeFetch = () -> {};
        int fetches;

        @Override
        public long currentVersion() {
            return version;
        }

        @Override
        public List<PolicyRow> fetch() {
            beforeFetch.run();
            fetches++;
            if (failure != null) {
                throw failure;
            }
            return rows;
        }
    }

    final FakeSource source = new FakeSource();
    final CasbinPolicyAdapter adapter = new CasbinPolicyAdapter();
    final SyncedEnforcer enforcer = CasbinConfig.newEnforcer(adapter);
    final PolicyReloader reloader = new PolicyReloader(source, adapter, enforcer);

    private boolean canDispatch() {
        return enforcer.enforce("u1", "c1", "trip.dispatch");
    }

    @Test
    void loadsRowsAndRemembersVersion() {
        assertThat(canDispatch()).isFalse();
        reloader.reload();
        assertThat(canDispatch()).isTrue();
        assertThat(reloader.loadedVersion()).isEqualTo(1);
    }

    @Test
    void reloadReplacesRemovedRows() {
        reloader.reload();
        source.rows = List.of();
        source.version = 2;
        reloader.reload();
        assertThat(canDispatch()).isFalse();
    }

    @Test
    void failedFetchKeepsPreviousPolicy() {
        reloader.reload();
        source.version = 2;
        source.failure = new IllegalStateException("database down");
        assertThatThrownBy(reloader::reload).isSameAs(source.failure);
        assertThat(canDispatch()).isTrue();
        assertThat(reloader.loadedVersion()).isEqualTo(1);
    }

    /** Dòng hỏng (sửa SQL tay) bị bỏ qua; phần còn lại vẫn nạp, nên việc thu hồi quyền vẫn có hiệu lực. */
    @Test
    void malformedRowsAreIgnoredAndTheRestStillApplies() {
        reloader.reload();
        source.version = 2;
        source.rows = List.of(
                new PolicyRow("p2", List.of("DISPATCHER", "c1", "trip.dispatch")),
                new PolicyRow("g", List.of("u2")),
                new PolicyRow("p", List.of("DISPATCHER", "c1")),
                new PolicyRow("p", List.of("DISPATCHER", "c1", "trip.read", "extra")),
                new PolicyRow("", List.of()),
                new PolicyRow("g", List.of("u1", "DISPATCHER", "c1")),
                new PolicyRow("p", List.of("DISPATCHER", "c1", "map.view")));

        reloader.reload();

        assertThat(reloader.loadedVersion()).isEqualTo(2);
        assertThat(enforcer.enforce("u1", "c1", "map.view")).isTrue();
        assertThat(canDispatch()).isFalse();
    }

    @Test
    void readsVersionBeforeRows() {
        source.beforeFetch = () -> source.version = 2; // một lần ghi commit chen giữa hai câu đọc
        reloader.reload();
        assertThat(reloader.loadedVersion()).isEqualTo(1);
        source.beforeFetch = () -> {};
        reloader.reloadIfStale();
        assertThat(reloader.loadedVersion()).isEqualTo(2);
        assertThat(source.fetches).isEqualTo(2);
    }

    @Test
    void reloadsOnlyForANewerOrDifferentVersion() {
        source.version = 5;
        reloader.reload();
        reloader.reloadIfNewer(5);
        reloader.reloadIfNewer(4);
        reloader.reloadIfStale();
        assertThat(source.fetches).isEqualTo(1);
        reloader.reloadIfNewer(6);
        assertThat(source.fetches).isEqualTo(2);
    }
}
