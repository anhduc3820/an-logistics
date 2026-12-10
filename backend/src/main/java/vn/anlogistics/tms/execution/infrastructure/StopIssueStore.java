package vn.anlogistics.tms.execution.infrastructure;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Ghi {@code execution.stop_issues} và {@code stop_issue_items} (DRV-06). Chỉ ghi thêm. */
@Repository
public class StopIssueStore {

    public record Issue(
            UUID id,
            UUID companyId,
            UUID eventId,
            UUID tripId,
            UUID stopId,
            UUID stopTaskId,
            UUID orderId,
            String issueType,
            String reasonCode,
            @Nullable String note,
            Instant createdAt) {}

    public record Item(@Nullable UUID orderItemId, @Nullable BigDecimal expectedQty, BigDecimal actualQty) {}

    private final JdbcClient jdbc;

    public StopIssueStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(Issue issue, List<Item> items) {
        jdbc.sql("""
                        insert into execution.stop_issues (
                            id, company_id, event_id, trip_id, stop_id, stop_task_id, order_id, issue_type,
                            reason_code, note, created_at)
                        values (:id, :companyId, :eventId, :tripId, :stopId, :stopTaskId, :orderId, :issueType,
                            :reasonCode, :note, :createdAt)""")
                .param("id", issue.id())
                .param("companyId", issue.companyId())
                .param("eventId", issue.eventId())
                .param("tripId", issue.tripId())
                .param("stopId", issue.stopId())
                .param("stopTaskId", issue.stopTaskId())
                .param("orderId", issue.orderId())
                .param("issueType", issue.issueType())
                .param("reasonCode", issue.reasonCode())
                .param("note", issue.note())
                .param("createdAt", Timestamp.from(issue.createdAt()))
                .update();
        int seq = 1;
        for (Item item : items) {
            jdbc.sql("""
                            insert into execution.stop_issue_items (
                                stop_issue_id, seq, order_item_id, expected_qty, actual_qty)
                            values (:issueId, :seq, :orderItemId, :expected, :actual)""")
                    .param("issueId", issue.id())
                    .param("seq", seq++)
                    .param("orderItemId", item.orderItemId())
                    .param("expected", item.expectedQty())
                    .param("actual", item.actualQty())
                    .update();
        }
    }
}
