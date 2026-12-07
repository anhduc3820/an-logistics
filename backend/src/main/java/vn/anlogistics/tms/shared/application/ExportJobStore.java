package vn.anlogistics.tms.shared.application;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.anlogistics.tms.shared.ExportJobs;
import vn.anlogistics.tms.shared.ExportKind;

/** Kho {@code shared.export_jobs}: khung việc xuất file dùng chung cho ORD-05, RPT-01, RPT-03 (Đ-26). */
@Repository
public class ExportJobStore implements ExportJobs {

    public record ExportJob(
            UUID id,
            UUID companyId,
            @Nullable UUID createdBy,
            ExportKind kind,
            Status status,
            @Nullable String s3Key,
            @Nullable String errorCode,
            Instant createdAt,
            @Nullable Instant finishedAt) {}

    private final JdbcClient jdbc;

    ExportJobStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void create(UUID id, UUID companyId, UUID createdBy, ExportKind kind, String paramsJson, Instant now) {
        jdbc.sql("""
                        insert into shared.export_jobs
                          (id, company_id, created_at, created_by, updated_at, updated_by, version, kind, params, status)
                        values (:id, :company, :now, :user, :now, :user, 0, :kind, cast(:params as jsonb), 'RUNNING')""")
                .param("id", id)
                .param("company", companyId)
                .param("now", Timestamp.from(now))
                .param("user", createdBy)
                .param("kind", kind.name())
                .param("params", paramsJson)
                .update();
    }

    @Override
    public void markDone(UUID companyId, UUID id, String s3Key, Instant now) {
        jdbc.sql("""
                        update shared.export_jobs
                        set status = 'DONE', s3_key = :key, finished_at = :now, updated_at = :now, version = version + 1
                        where company_id = :company and id = :id""")
                .param("company", companyId)
                .param("id", id)
                .param("key", s3Key)
                .param("now", Timestamp.from(now))
                .update();
    }

    @Override
    public void markFailed(UUID companyId, UUID id, String errorCode, Instant now) {
        jdbc.sql("""
                        update shared.export_jobs
                        set status = 'FAILED', error_code = :code, finished_at = :now, updated_at = :now,
                            version = version + 1
                        where company_id = :company and id = :id""")
                .param("company", companyId)
                .param("id", id)
                .param("code", errorCode)
                .param("now", Timestamp.from(now))
                .update();
    }

    public Optional<ExportJob> find(UUID companyId, UUID id) {
        return jdbc.sql("""
                        select id, company_id, created_by, kind, status, s3_key, error_code, created_at, finished_at
                        from shared.export_jobs where company_id = :company and id = :id""")
                .param("company", companyId)
                .param("id", id)
                .query((rs, n) -> new ExportJob(
                        rs.getObject("id", UUID.class),
                        rs.getObject("company_id", UUID.class),
                        rs.getObject("created_by", UUID.class),
                        ExportKind.valueOf(rs.getString("kind")),
                        Status.valueOf(rs.getString("status")),
                        rs.getString("s3_key"),
                        rs.getString("error_code"),
                        rs.getTimestamp("created_at").toInstant(),
                        rs.getTimestamp("finished_at") == null
                                ? null
                                : rs.getTimestamp("finished_at").toInstant()))
                .optional();
    }
}
