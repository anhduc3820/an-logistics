package vn.anlogistics.tms.execution.infrastructure;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.anlogistics.tms.execution.domain.ProofKind;

/** Kho dữ liệu bảng chỉ ghi thêm {@code execution.proofs} (tab 3 § Thực hiện chuyến, Đ-03, Đ-29). */
@Repository
public class ProofStore {

    public record ProofRow(
            UUID id,
            UUID companyId,
            UUID eventId,
            @Nullable UUID stopTaskId,
            ProofKind kind,
            String s3Key,
            String sha256,
            String contentType,
            int bytes,
            boolean captureFallback,
            Instant capturedAt,
            Instant createdAt) {}

    private final JdbcClient jdbc;

    public ProofStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(ProofRow proof) {
        jdbc.sql("""
                        insert into execution.proofs (
                            id, company_id, event_id, stop_task_id, kind, s3_key, sha256,
                            content_type, bytes, capture_fallback, captured_at, created_at
                        ) values (
                            :id, :companyId, :eventId, :stopTaskId, :kind, :s3Key, :sha256,
                            :contentType, :bytes, :captureFallback, :capturedAt, :createdAt
                        )""")
                .param("id", proof.id())
                .param("companyId", proof.companyId())
                .param("eventId", proof.eventId())
                .param("stopTaskId", proof.stopTaskId())
                .param("kind", proof.kind().name())
                .param("s3Key", proof.s3Key())
                .param("sha256", proof.sha256())
                .param("contentType", proof.contentType())
                .param("bytes", proof.bytes())
                .param("captureFallback", proof.captureFallback())
                .param("capturedAt", Timestamp.from(proof.capturedAt()))
                .param("createdAt", Timestamp.from(proof.createdAt()))
                .update();
    }

    public List<ProofRow> findByEventId(UUID companyId, UUID eventId) {
        return jdbc.sql("""
                        select id, company_id, event_id, stop_task_id, kind, s3_key, sha256,
                               content_type, bytes, capture_fallback, captured_at, created_at
                        from execution.proofs
                        where company_id = :companyId and event_id = :eventId
                        order by created_at, id""")
                .param("companyId", companyId)
                .param("eventId", eventId)
                .query((rs, rowNum) -> {
                    UUID taskId = rs.getObject("stop_task_id", UUID.class);
                    return new ProofRow(
                            rs.getObject("id", UUID.class),
                            rs.getObject("company_id", UUID.class),
                            rs.getObject("event_id", UUID.class),
                            taskId,
                            ProofKind.valueOf(rs.getString("kind")),
                            rs.getString("s3_key"),
                            rs.getString("sha256"),
                            rs.getString("content_type"),
                            rs.getInt("bytes"),
                            rs.getBoolean("capture_fallback"),
                            rs.getTimestamp("captured_at").toInstant(),
                            rs.getTimestamp("created_at").toInstant());
                })
                .list();
    }
}
