package vn.anlogistics.tms.execution.infrastructure;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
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

    /** Ảnh chưa bị xoá khỏi S3 và đủ tuổi để xét hạn lưu (Đ-51). */
    public record PurgeCandidate(UUID id, @Nullable UUID stopTaskId, String s3Key, Instant capturedAt) {}

    /** Một trang ảnh chưa xoá, chụp trước {@code cutoff}, theo thứ tự ({@code captured_at}, {@code id}). */
    public List<PurgeCandidate> findUnpurgedCapturedBefore(
            UUID companyId, Instant cutoff, @Nullable Instant afterCapturedAt, @Nullable UUID afterId, int limit) {
        return jdbc.sql("""
                        select p.id, p.stop_task_id, p.s3_key, p.captured_at
                        from execution.proofs p
                        where p.company_id = :companyId and p.captured_at < :cutoff
                          and (cast(:afterAt as timestamptz) is null
                               or (p.captured_at, p.id) > (cast(:afterAt as timestamptz), cast(:afterId as uuid)))
                          and not exists (select 1 from execution.proof_purges x where x.proof_id = p.id)
                        order by p.captured_at, p.id
                        limit :limit""")
                .param("companyId", companyId)
                .param("cutoff", Timestamp.from(cutoff))
                .param("afterAt", afterCapturedAt == null ? null : Timestamp.from(afterCapturedAt))
                .param("afterId", afterId)
                .param("limit", limit)
                .query(ProofStore::mapCandidate)
                .list();
    }

    /** Ảnh chưa xoá của các việc có hạn riêng ngắn (Đ-51). */
    public List<PurgeCandidate> findUnpurgedByTasks(UUID companyId, Collection<UUID> stopTaskIds) {
        if (stopTaskIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("""
                        select p.id, p.stop_task_id, p.s3_key, p.captured_at
                        from execution.proofs p
                        where p.company_id = :companyId and p.stop_task_id in (:ids)
                          and not exists (select 1 from execution.proof_purges x where x.proof_id = p.id)
                        order by p.captured_at, p.id""")
                .param("companyId", companyId)
                .param("ids", stopTaskIds)
                .query(ProofStore::mapCandidate)
                .list();
    }

    /** Ghi lại ảnh đã xoá khỏi S3; dòng {@code proofs} giữ nguyên. Gọi lại với cùng ảnh không lỗi. */
    public void markPurged(UUID companyId, UUID proofId, Instant now) {
        jdbc.sql("""
                        insert into execution.proof_purges (proof_id, company_id, purged_at)
                        values (:proofId, :companyId, :now)
                        on conflict (proof_id) do nothing""")
                .param("proofId", proofId)
                .param("companyId", companyId)
                .param("now", Timestamp.from(now))
                .update();
    }

    private static PurgeCandidate mapCandidate(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        return new PurgeCandidate(
                rs.getObject("id", UUID.class),
                rs.getObject("stop_task_id", UUID.class),
                rs.getString("s3_key"),
                rs.getTimestamp("captured_at").toInstant());
    }
}
