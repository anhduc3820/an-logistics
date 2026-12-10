package vn.anlogistics.tms.settlement.infrastructure;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Lưu trữ {@code settlement.photo_links}: đường dẫn ảnh có hạn trong bảng kê (RPT-01, Đ-05, Đ-25). */
@Repository
public class PhotoLinkStore {

    private final JdbcClient jdbc;

    public PhotoLinkStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(String code, UUID companyId, UUID proofId, String s3Key, Instant expiresAt, Instant now) {
        jdbc.sql("""
                        insert into settlement.photo_links (code, company_id, proof_id, s3_key, expires_at, created_at)
                        values (:code, :companyId, :proofId, :s3Key, :expiresAt, :now)""")
                .param("code", code)
                .param("companyId", companyId)
                .param("proofId", proofId)
                .param("s3Key", s3Key)
                .param("expiresAt", Timestamp.from(expiresAt))
                .param("now", Timestamp.from(now))
                .update();
    }

    /** Khoá S3 nếu mã còn hạn; mã không tồn tại và mã hết hạn cho cùng một kết quả rỗng. */
    public Optional<String> findActiveKey(String code, Instant now) {
        return jdbc.sql("select s3_key from settlement.photo_links where code = :code and expires_at > :now")
                .param("code", code)
                .param("now", Timestamp.from(now))
                .query(String.class)
                .optional();
    }

    public int deleteExpired(Instant now) {
        return jdbc.sql("delete from settlement.photo_links where expires_at <= :now")
                .param("now", Timestamp.from(now))
                .update();
    }
}
