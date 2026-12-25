package vn.anlogistics.tms.settlement.infrastructure;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.anlogistics.tms.settlement.domain.PeriodReadiness;

/** Dữ liệu để biết kỳ còn việc dở (BR-24, Đ-71): lần sửa chờ duyệt, trạng thái đơn hiện tại, chuyến có số liệu bất thường. */
@Repository
public class PeriodReadinessStore {

    private final JdbcClient jdbc;

    PeriodReadinessStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Sự kiện tới sai thứ tự được: {@code PENDING} không bao giờ đè lên trạng thái cuối. */
    public void saveCorrectionState(
            UUID companyId,
            UUID correctionId,
            UUID tripId,
            @Nullable String field,
            @Nullable Instant requestedAt,
            String state,
            Instant now) {
        jdbc.sql("""
                        insert into settlement.pending_corrections as p
                          (correction_id, company_id, trip_id, field, requested_at, state, updated_at)
                        values (:id, :companyId, :tripId, :field, :requestedAt, :state, :now)
                        on conflict (correction_id) do update set
                          field = coalesce(p.field, excluded.field),
                          requested_at = coalesce(p.requested_at, excluded.requested_at),
                          state = case when p.state = 'PENDING' then excluded.state else p.state end,
                          updated_at = excluded.updated_at""")
                .param("id", correctionId)
                .param("companyId", companyId)
                .param("tripId", tripId)
                .param("field", field)
                .param("requestedAt", requestedAt == null ? null : Timestamp.from(requestedAt))
                .param("state", state)
                .param("now", Timestamp.from(now))
                .update();
    }

    /** Chỉ sự kiện mới hơn được ghi. Chạm đúng hai cột riêng nên không cần khoá công ty. */
    public void saveOrderStatus(UUID companyId, UUID orderId, String status, Instant occurredAt, Instant now) {
        jdbc.sql("""
                        insert into settlement.order_snapshots as o
                          (order_id, company_id, current_status, current_status_at, updated_at)
                        values (:orderId, :companyId, :status, :at, :now)
                        on conflict (order_id) do update set
                          current_status = excluded.current_status,
                          current_status_at = excluded.current_status_at,
                          updated_at = excluded.updated_at
                        where o.current_status_at is null or o.current_status_at <= excluded.current_status_at""")
                .param("orderId", orderId)
                .param("companyId", companyId)
                .param("status", status)
                .param("at", Timestamp.from(occurredAt))
                .param("now", Timestamp.from(now))
                .update();
    }

    public void addTripAnomaly(UUID companyId, UUID tripId, String anomalyCode, Instant now) {
        jdbc.sql("""
                        insert into settlement.trip_snapshots as t (trip_id, company_id, anomaly_codes, updated_at)
                        values (:tripId, :companyId, array[:code], :now)
                        on conflict (trip_id) do update set
                          anomaly_codes = array_append(t.anomaly_codes, :code),
                          updated_at = excluded.updated_at
                        where not (:code = any(t.anomaly_codes))""")
                .param("tripId", tripId)
                .param("companyId", companyId)
                .param("code", anomalyCode)
                .param("now", Timestamp.from(now))
                .update();
    }

    public List<PeriodReadiness.Line> lines(UUID companyId, UUID periodId) {
        return jdbc.sql("""
                        select l.order_id, l.data->>'orderCode' as order_code, l.data->>'orderStatus' as order_status,
                               l.data->>'paperworkStatus' as paperwork_status, o.current_status,
                               coalesce(jsonb_exists(l.data->'factFlags', 'handled_by_missing'), false)
                                 as handled_by_missing,
                               exists (select 1 from unnest(o.trip_ids) x
                                       left join settlement.trip_snapshots t on t.trip_id = x
                                       where t.trip_data is null) as trip_open,
                               exists (select 1 from settlement.trip_snapshots t
                                       where t.trip_id = any(o.trip_ids) and cardinality(t.anomaly_codes) > 0)
                                 as trip_anomaly,
                               exists (select 1 from settlement.pending_corrections c
                                       where c.company_id = l.company_id and c.trip_id = any(o.trip_ids)
                                         and c.state = 'PENDING') as correction_pending,
                               exists (select 1 from settlement.period_discrepancies d
                                       where d.period_id = l.period_id and d.order_id = l.order_id
                                         and d.status = 'OPEN') as discrepancy_open
                        from settlement.statement_lines l
                        left join settlement.order_snapshots o on o.order_id = l.order_id
                        where l.company_id = :companyId and l.period_id = :periodId
                        order by order_code, l.order_id""")
                .param("companyId", companyId)
                .param("periodId", periodId)
                .query((rs, n) -> new PeriodReadiness.Line(
                        rs.getObject("order_id", UUID.class),
                        rs.getString("order_code"),
                        rs.getString("order_status"),
                        rs.getString("current_status"),
                        rs.getString("paperwork_status"),
                        rs.getBoolean("handled_by_missing"),
                        rs.getBoolean("trip_open"),
                        rs.getBoolean("trip_anomaly"),
                        rs.getBoolean("correction_pending"),
                        rs.getBoolean("discrepancy_open")))
                .list();
    }
}
