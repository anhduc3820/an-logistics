package vn.anlogistics.tms.execution.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DeadlockLoserDataAccessException;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.dao.RecoverableDataAccessException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionSystemException;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.StorageUnavailableException;

/** TC-010-U1: lỗi nào thì điện thoại gửi lại cả lô, lỗi nào chỉ từ chối một sự kiện (ENG-010). */
class TemporaryFailureTest {

    static Stream<Throwable> temporary() {
        return Stream.of(
                new CannotAcquireLockException("lock timeout"),
                new DeadlockLoserDataAccessException("deadlock", null),
                new ObjectOptimisticLockingFailureException(Object.class, "id"),
                new QueryTimeoutException("timeout"),
                new RecoverableDataAccessException("recoverable"),
                new DataAccessResourceFailureException("connection"),
                new CannotCreateTransactionException("pool"),
                new StorageUnavailableException(new RuntimeException("s3")),
                new TransactionSystemException("commit", new SQLException("connection lost", "08006")),
                new IllegalStateException(new RuntimeException(new CannotAcquireLockException("nested"))));
    }

    static Stream<Throwable> permanent() {
        return Stream.of(
                new IllegalStateException("bug"),
                new NullPointerException(),
                new DataIntegrityViolationException("constraint", new SQLException("not null", "23502")),
                new EmptyResultDataAccessException(1),
                new BusinessRuleViolation(ErrorCode.VALIDATION_FAILED));
    }

    @ParameterizedTest
    @MethodSource("temporary")
    void temporaryErrorsStopTheBatch(Throwable error) {
        assertThat(TemporaryFailure.isTemporary(error)).isTrue();
    }

    @ParameterizedTest
    @MethodSource("permanent")
    void otherErrorsRefuseOnlyTheEvent(Throwable error) {
        assertThat(TemporaryFailure.isTemporary(error)).isFalse();
    }
}
