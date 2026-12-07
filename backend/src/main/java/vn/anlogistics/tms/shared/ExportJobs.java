package vn.anlogistics.tms.shared;

import java.time.Instant;
import java.util.UUID;

/**
 * Cổng ghi việc xuất file ({@code shared.export_jobs}) cho phân hệ tạo file (ORD-05, RPT-01, RPT-03; Đ-26). Đọc việc
 * đi qua {@code GET /exports/{id}}.
 */
public interface ExportJobs {

    enum Status {
        QUEUED,
        RUNNING,
        DONE,
        FAILED
    }

    void create(UUID id, UUID companyId, UUID createdBy, ExportKind kind, String paramsJson, Instant now);

    void markDone(UUID companyId, UUID id, String s3Key, Instant now);

    void markFailed(UUID companyId, UUID id, String errorCode, Instant now);
}
