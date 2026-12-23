package vn.anlogistics.tms.execution.application;

import java.sql.SQLException;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.RecoverableDataAccessException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.transaction.CannotCreateTransactionException;
import vn.anlogistics.tms.shared.StorageUnavailableException;

/** Lỗi hạ tầng tạm thời khi xử lý sự kiện tài xế: gửi lại nguyên lô sau đó có thể thành công. */
final class TemporaryFailure {

    private static final int MAX_CAUSES = 20;

    /** Nhóm SQLState của PostgreSQL: mất kết nối, xung đột giao dịch, hết tài nguyên, máy chủ dừng, chờ khoá quá hạn. */
    private static final Set<String> TEMPORARY_SQL_CLASSES = Set.of("08", "40", "53", "57", "55");

    private TemporaryFailure() {}

    static boolean isTemporary(Throwable error) {
        Throwable current = error;
        for (int depth = 0; current != null && depth < MAX_CAUSES; depth++) {
            if (matches(current)) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private static boolean matches(Throwable error) {
        return switch (error) {
            // gồm cả khoá lạc quan, deadlock và chờ khoá quá hạn
            case TransientDataAccessException ex -> true;
            case RecoverableDataAccessException ex -> true;
            case DataAccessResourceFailureException ex -> true;
            case CannotCreateTransactionException ex -> true;
            case StorageUnavailableException ex -> true;
            case SQLException ex -> isTemporarySqlState(ex.getSQLState());
            default -> false;
        };
    }

    private static boolean isTemporarySqlState(@Nullable String state) {
        return state != null && state.length() == 5 && TEMPORARY_SQL_CLASSES.contains(state.substring(0, 2));
    }
}
