package vn.anlogistics.tms;

import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.ActorPrincipal;

/**
 * Chạy nhiều giao dịch song song theo thứ tự do kiểm thử quyết định (tab 9 § Kiểm thử đua). Mỗi {@link #start} mở một
 * giao dịch trên luồng riêng, chạy use case trong đó rồi giữ, chưa commit, tới khi gọi {@link Held#commit()}. Không dùng
 * {@code sleep}: giao dịch bị chặn được nhận ra từ {@code pg_blocking_pids}.
 */
public final class ConcurrentTransactions implements AutoCloseable {

    private static final Duration LIMIT = Duration.ofSeconds(20);
    private static final String LOCK_TIMEOUT = "10s"; // ngắn hơn LIMIT để lỗi khoá hiện ra trước khi kiểm thử hết giờ

    private final ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor();
    private final JdbcClient jdbc;
    private final TransactionTemplate transactions;

    public ConcurrentTransactions(JdbcClient jdbc, PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    private record Principal(Actor actor) implements ActorPrincipal {}

    /** Chạy {@code work} dưới danh nghĩa {@code actor} trong một giao dịch mới và giữ giao dịch đó mở. */
    public <T> Held<T> start(Actor actor, Supplier<T> work) {
        var held = new Held<T>();
        threads.execute(() -> held.run(actor, work));
        return held;
    }

    /** Giao dịch còn mở cũng được thả ra để không giữ khoá sang kiểm thử khác. */
    @Override
    public void close() {
        threads.shutdownNow();
        try {
            if (!threads.awaitTermination(LIMIT.toSeconds(), TimeUnit.SECONDS)) {
                throw new IllegalStateException("Giao dịch của kiểm thử chưa kết thúc");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public final class Held<T> {

        private final CompletableFuture<Integer> pid = new CompletableFuture<>();
        private final CountDownLatch worked = new CountDownLatch(1);
        private final CountDownLatch release = new CountDownLatch(1);
        private final CompletableFuture<@Nullable T> result = new CompletableFuture<>();

        private void run(Actor actor, Supplier<T> work) {
            SecurityContextHolder.getContext()
                    .setAuthentication(new UsernamePasswordAuthenticationToken(new Principal(actor), null, List.of()));
            try {
                result.complete(transactions.execute(status -> {
                    pid.complete(jdbc.sql("select pg_backend_pid()")
                            .query(Integer.class)
                            .single());
                    jdbc.sql("select set_config('lock_timeout', :limit, true)")
                            .param("limit", LOCK_TIMEOUT)
                            .query(String.class)
                            .single();
                    T value = work.get();
                    worked.countDown();
                    awaitRelease();
                    return value;
                }));
            } catch (Throwable e) {
                pid.completeExceptionally(e);
                result.completeExceptionally(e);
            } finally {
                SecurityContextHolder.clearContext();
            }
        }

        private void awaitRelease() {
            try {
                if (!release.await(LIMIT.toSeconds(), TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Kiểm thử không gọi commit()");
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }

        /** Chờ use case chạy xong; giao dịch vẫn mở và vẫn giữ khoá. */
        public Held<T> awaitWorked() {
            await().atMost(LIMIT).until(() -> worked.getCount() == 0 || result.isDone());
            if (result.isCompletedExceptionally()) {
                commit();
            }
            return this;
        }

        /**
         * Chờ tới khi use case chạy xong, đã lỗi, hoặc đang đợi khoá của giao dịch khác.
         *
         * @return {@code true} khi đang đợi khoá
         */
        public boolean awaitWorkedOrBlocked() {
            int backend = pid.orTimeout(LIMIT.toSeconds(), TimeUnit.SECONDS).join();
            await().atMost(LIMIT).until(() -> worked.getCount() == 0 || result.isDone() || isBlocked(backend));
            return worked.getCount() > 0 && !result.isDone();
        }

        private boolean isBlocked(int backend) {
            return jdbc.sql("select cardinality(pg_blocking_pids(:pid)) > 0")
                    .param("pid", backend)
                    .query(Boolean.class)
                    .single();
        }

        /** Cho giao dịch commit, trả kết quả của use case; lỗi của use case được ném lại nguyên vẹn. */
        public @Nullable T commit() {
            release.countDown();
            try {
                return result.get(LIMIT.toSeconds(), TimeUnit.SECONDS);
            } catch (java.util.concurrent.ExecutionException e) {
                if (e.getCause() instanceof RuntimeException cause) {
                    throw cause;
                }
                throw new CompletionException(e.getCause());
            } catch (TimeoutException e) {
                throw new IllegalStateException("Giao dịch không kết thúc trong " + LIMIT, e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }
    }
}
