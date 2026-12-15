package vn.anlogistics.tms.notification.infrastructure;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import vn.anlogistics.tms.notification.domain.TrackedOrder;
import vn.anlogistics.tms.notification.domain.TrackedOrder.Point;

/** Đọc ghi {@code notification.tracked_orders}, bản chiếu đơn dựng từ sự kiện (Đ-47). */
@Repository
public class TrackedOrderStore {

    private static final TypeReference<List<Point>> POINTS = new TypeReference<>() {};

    private static final String COLUMNS = """
            order_id, company_id, customer_id, order_code, order_type, status, points, trip_id, vehicle_id,
            next_stop_is_own, finished_at, plan_at""";

    private final JdbcClient jdbc;
    private final JsonMapper json;

    TrackedOrderStore(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    /** Khoá dòng để hai sự kiện của cùng một đơn xử lý song song không ghi đè nhau. */
    public Optional<TrackedOrder> findForUpdate(UUID companyId, UUID orderId) {
        return jdbc.sql(
                        "select " + COLUMNS
                                + " from notification.tracked_orders where company_id = :companyId and order_id = :orderId for update")
                .param("companyId", companyId)
                .param("orderId", orderId)
                .query((rs, n) -> map(rs))
                .optional();
    }

    public Optional<TrackedOrder> find(UUID companyId, UUID orderId) {
        return jdbc.sql("select " + COLUMNS
                        + " from notification.tracked_orders where company_id = :companyId and order_id = :orderId")
                .param("companyId", companyId)
                .param("orderId", orderId)
                .query((rs, n) -> map(rs))
                .optional();
    }

    /** Các đơn đang gắn với chuyến, để tính lại điểm kế tiếp khi kế hoạch chuyến đổi. */
    public List<TrackedOrder> findByTrip(UUID companyId, UUID tripId) {
        return jdbc.sql(
                        "select " + COLUMNS
                                + " from notification.tracked_orders where company_id = :companyId and trip_id = :tripId order by order_id for update")
                .param("companyId", companyId)
                .param("tripId", tripId)
                .query((rs, n) -> map(rs))
                .list();
    }

    public List<TrackedOrder> findAll(UUID companyId, List<UUID> orderIds) {
        if (orderIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql(
                        "select " + COLUMNS
                                + " from notification.tracked_orders where company_id = :companyId and order_id in (:ids) order by order_id for update")
                .param("companyId", companyId)
                .param("ids", orderIds)
                .query((rs, n) -> map(rs))
                .list();
    }

    /** Xoá bản chiếu của đơn đã kết thúc trước mốc và không còn đường dẫn nào (Đ-47). */
    public int deleteFinishedBeforeWithoutLink(Instant cutoff) {
        return jdbc.sql("""
                        delete from notification.tracked_orders t
                        where t.finished_at < :cutoff
                          and not exists (select 1 from notification.tracking_links l where l.order_id = t.order_id)""").param("cutoff", Timestamp.from(cutoff)).update();
    }

    public void save(TrackedOrder order, Instant now) {
        jdbc.sql("""
                        insert into notification.tracked_orders (
                            order_id, company_id, customer_id, order_code, order_type, status, points, trip_id,
                            vehicle_id, next_stop_is_own, finished_at, plan_at, updated_at)
                        values (:orderId, :companyId, :customerId, :orderCode, :orderType, :status,
                                cast(:points as jsonb), :tripId, :vehicleId, :nextStopIsOwn, :finishedAt, :planAt, :now)
                        on conflict (order_id) do update set
                            order_code = excluded.order_code, status = excluded.status, points = excluded.points,
                            trip_id = excluded.trip_id, vehicle_id = excluded.vehicle_id,
                            next_stop_is_own = excluded.next_stop_is_own, finished_at = excluded.finished_at,
                            plan_at = excluded.plan_at,
                            updated_at = excluded.updated_at""")
                .param("orderId", order.orderId())
                .param("companyId", order.companyId())
                .param("customerId", order.customerId())
                .param("orderCode", order.orderCode())
                .param("orderType", order.orderType())
                .param("status", order.status())
                .param("points", json.writeValueAsString(order.points()))
                .param("tripId", order.tripId())
                .param("vehicleId", order.vehicleId())
                .param("nextStopIsOwn", order.nextStopIsOwn())
                .param("finishedAt", order.finishedAt() == null ? null : Timestamp.from(order.finishedAt()))
                .param("planAt", order.planAt() == null ? null : Timestamp.from(order.planAt()))
                .param("now", Timestamp.from(now))
                .update();
    }

    private TrackedOrder map(java.sql.ResultSet rs) throws java.sql.SQLException {
        var finished = rs.getTimestamp("finished_at");
        var planAt = rs.getTimestamp("plan_at");
        return new TrackedOrder(
                rs.getObject("order_id", UUID.class),
                rs.getObject("company_id", UUID.class),
                rs.getObject("customer_id", UUID.class),
                rs.getString("order_code"),
                rs.getString("order_type"),
                rs.getString("status"),
                json.readValue(rs.getString("points"), POINTS),
                rs.getObject("trip_id", UUID.class),
                rs.getObject("vehicle_id", UUID.class),
                rs.getBoolean("next_stop_is_own"),
                finished == null ? null : finished.toInstant(),
                planAt == null ? null : planAt.toInstant());
    }
}
