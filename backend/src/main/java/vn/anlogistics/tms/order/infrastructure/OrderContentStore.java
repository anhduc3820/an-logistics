package vn.anlogistics.tms.order.infrastructure;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.anlogistics.tms.order.domain.FailureParty;
import vn.anlogistics.tms.order.domain.OrderPointStatus;
import vn.anlogistics.tms.order.domain.OrderPointType;

/** Nội dung của đơn: điểm lấy, điểm giao ({@code ordering.order_points}) và dòng hàng ({@code ordering.order_items}). */
@Repository
public class OrderContentStore {

    private final JdbcClient jdbc;

    OrderContentStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insertPoints(UUID companyId, List<OrderStore.OrderPointRow> points, Instant now, UUID actorId) {
        for (OrderStore.OrderPointRow p : points) {
            insertPoint(companyId, p, now, actorId);
        }
    }

    public void insertPoint(UUID companyId, OrderStore.OrderPointRow p, Instant now, @Nullable UUID actorId) {
        boolean hasGeo = p.lat() != null && p.lng() != null;
        String sql = hasGeo ? """
                        insert into ordering.order_points (
                            id, company_id, created_at, created_by, updated_at, updated_by, version,
                            order_id, seq, type, attempt_no, previous_point_id, party_id, location_id,
                            address_text, geo, contact_name, contact_phone, window_from, window_to,
                            status, trip_id, failure_party
                        ) values (
                            :id, :companyId, :now, :actorId, :now, :actorId, 0,
                            :orderId, :seq, :type, :attemptNo, :previousPointId, :partyId, :locationId,
                            :addressText, ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography,
                            :contactName, :contactPhone, :windowFrom, :windowTo,
                            :status, :tripId, :failureParty
                        )""" : """
                        insert into ordering.order_points (
                            id, company_id, created_at, created_by, updated_at, updated_by, version,
                            order_id, seq, type, attempt_no, previous_point_id, party_id, location_id,
                            address_text, geo, contact_name, contact_phone, window_from, window_to,
                            status, trip_id, failure_party
                        ) values (
                            :id, :companyId, :now, :actorId, :now, :actorId, 0,
                            :orderId, :seq, :type, :attemptNo, :previousPointId, :partyId, :locationId,
                            :addressText, null,
                            :contactName, :contactPhone, :windowFrom, :windowTo,
                            :status, :tripId, :failureParty
                        )""";
        var spec = jdbc.sql(sql)
                .param("id", p.id())
                .param("companyId", companyId)
                .param("now", Timestamp.from(now))
                .param("actorId", actorId)
                .param("orderId", p.orderId())
                .param("seq", p.seq())
                .param("type", p.type().name())
                .param("attemptNo", p.attemptNo())
                .param("previousPointId", p.previousPointId())
                .param("partyId", p.partyId())
                .param("locationId", p.locationId())
                .param("addressText", p.addressText())
                .param("contactName", p.contactName())
                .param("contactPhone", p.contactPhone())
                .param("windowFrom", OrderStore.toTs(p.windowFrom()))
                .param("windowTo", OrderStore.toTs(p.windowTo()))
                .param("status", p.status().name())
                .param("tripId", p.tripId())
                .param(
                        "failureParty",
                        p.failureParty() != null ? p.failureParty().name() : null);
        if (hasGeo) {
            spec = spec.param("lng", p.lng()).param("lat", p.lat());
        }
        spec.update();
    }

    public void insertItems(UUID companyId, List<OrderStore.OrderItemRow> items, Instant now, @Nullable UUID actorId) {
        for (OrderStore.OrderItemRow item : items) {
            jdbc.sql("""
                            insert into ordering.order_items (
                                id, company_id, created_at, created_by, updated_at, updated_by, version,
                                order_id, seq, sku, name, unit, quantity, weight_kg, volume_m3
                            ) values (
                                :id, :companyId, :now, :actorId, :now, :actorId, 0,
                                :orderId, :seq, :sku, :name, :unit, :quantity, :weightKg, :volumeM3
                            )""")
                    .param("id", item.id())
                    .param("companyId", companyId)
                    .param("now", Timestamp.from(now))
                    .param("actorId", actorId)
                    .param("orderId", item.orderId())
                    .param("seq", item.seq())
                    .param("sku", item.sku())
                    .param("name", item.name())
                    .param("unit", item.unit())
                    .param("quantity", item.quantity())
                    .param("weightKg", item.weightKg())
                    .param("volumeM3", item.volumeM3())
                    .update();
        }
    }

    public List<OrderStore.OrderPointRow> findPoints(UUID companyId, UUID orderId) {
        return findAllPoints(companyId, orderId).stream()
                .filter(p -> p.status() != OrderPointStatus.CANCELLED)
                .toList();
    }

    public List<OrderStore.OrderPointRow> findAllPoints(UUID companyId, UUID orderId) {
        return jdbc.sql("""
                        select id, order_id, seq, type, attempt_no, previous_point_id, party_id, location_id,
                               address_text, ST_Y(geo::geometry) as lat, ST_X(geo::geometry) as lng,
                               contact_name, contact_phone, window_from, window_to, status, trip_id, failure_party
                        from ordering.order_points
                        where company_id = :companyId and order_id = :orderId
                        order by seq asc, attempt_no asc""")
                .param("companyId", companyId)
                .param("orderId", orderId)
                .query(OrderContentStore::mapPoint)
                .list();
    }

    public List<OrderStore.OrderItemRow> findItems(UUID companyId, UUID orderId) {
        return jdbc.sql("""
                        select id, order_id, seq, sku, name, unit, quantity, weight_kg, volume_m3
                        from ordering.order_items
                        where company_id = :companyId and order_id = :orderId and archived_at is null
                        order by seq asc""")
                .param("companyId", companyId)
                .param("orderId", orderId)
                .query(OrderContentStore::mapItem)
                .list();
    }

    /** Ghi đè nội dung một điểm của đơn chưa vào chuyến (Đ-35: không xoá dòng). */
    public void updatePoint(UUID companyId, OrderStore.OrderPointRow p, Instant now, UUID actorId) {
        jdbc.sql("""
                        update ordering.order_points
                        set type = :type, party_id = :partyId, location_id = :locationId, address_text = :addressText,
                            geo = case when cast(:lng as double precision) is null
                                        or cast(:lat as double precision) is null then null
                                  else ST_SetSRID(ST_MakePoint(cast(:lng as double precision),
                                                               cast(:lat as double precision)), 4326)::geography end,
                            contact_name = :contactName, contact_phone = :contactPhone,
                            window_from = :windowFrom, window_to = :windowTo,
                            status = :status, trip_id = null, failure_party = null,
                            updated_at = :now, updated_by = :actorId, version = version + 1
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", p.id())
                .param("type", p.type().name())
                .param("partyId", p.partyId())
                .param("locationId", p.locationId())
                .param("addressText", p.addressText())
                .param("lng", p.lng())
                .param("lat", p.lat())
                .param("contactName", p.contactName())
                .param("contactPhone", p.contactPhone())
                .param("windowFrom", OrderStore.toTs(p.windowFrom()))
                .param("windowTo", OrderStore.toTs(p.windowTo()))
                .param("status", p.status().name())
                .param("now", Timestamp.from(now))
                .param("actorId", actorId)
                .update();
    }

    /** @param actorId {@code null} khi hệ thống huỷ */
    public void cancelPoint(UUID companyId, UUID pointId, Instant now, @Nullable UUID actorId) {
        jdbc.sql("""
                        update ordering.order_points
                        set status = 'CANCELLED', trip_id = null, updated_at = :now, updated_by = :actorId,
                            version = version + 1
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", pointId)
                .param("now", Timestamp.from(now))
                .param("actorId", actorId)
                .update();
    }

    public void updateItem(UUID companyId, OrderStore.OrderItemRow item, Instant now, UUID actorId) {
        jdbc.sql("""
                        update ordering.order_items
                        set sku = :sku, name = :name, unit = :unit, quantity = :quantity, weight_kg = :weightKg,
                            volume_m3 = :volumeM3, updated_at = :now, updated_by = :actorId, version = version + 1
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", item.id())
                .param("sku", item.sku())
                .param("name", item.name())
                .param("unit", item.unit())
                .param("quantity", item.quantity())
                .param("weightKg", item.weightKg())
                .param("volumeM3", item.volumeM3())
                .param("now", Timestamp.from(now))
                .param("actorId", actorId)
                .update();
    }

    public void archiveItem(UUID companyId, UUID itemId, Instant now, UUID actorId) {
        jdbc.sql("""
                        update ordering.order_items
                        set archived_at = :now, updated_at = :now, updated_by = :actorId, version = version + 1
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", itemId)
                .param("now", Timestamp.from(now))
                .param("actorId", actorId)
                .update();
    }

    public void markPointFailed(UUID companyId, UUID pointId, FailureParty failureParty, Instant now, UUID actorId) {
        jdbc.sql("""
                        update ordering.order_points
                        set status = 'FAILED',
                            failure_party = :failureParty,
                            updated_at = :now,
                            updated_by = :actorId,
                            version = version + 1
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", pointId)
                .param("failureParty", failureParty.name())
                .param("now", Timestamp.from(now))
                .param("actorId", actorId)
                .update();
    }

    /** {@code eventAt} là {@code occurredAt} của sự kiện; sự kiện cũ hơn lần đã áp dụng bị bỏ qua (Đ-37). */
    public void updatePointFromStopTask(
            UUID companyId,
            UUID pointId,
            OrderPointStatus status,
            @Nullable UUID tripId,
            @Nullable FailureParty failureParty,
            Instant eventAt,
            Instant now) {
        jdbc.sql("""
                        update ordering.order_points
                        set status = :status,
                            trip_id = :tripId,
                            failure_party = coalesce(:failureParty, failure_party),
                            stop_task_changed_at = :eventAt,
                            updated_at = :now,
                            version = version + 1
                        where company_id = :companyId and id = :id and status <> 'CANCELLED'
                          and (stop_task_changed_at is null or stop_task_changed_at <= :eventAt)
                          and not exists (select 1 from ordering.order_points newer
                                          where newer.previous_point_id = :id)""")
                .param("companyId", companyId)
                .param("id", pointId)
                .param("status", status.name())
                .param("tripId", tripId)
                .param("failureParty", failureParty == null ? null : failureParty.name())
                .param("eventAt", Timestamp.from(eventAt))
                .param("now", Timestamp.from(now))
                .update();
    }

    private static OrderStore.OrderPointRow mapPoint(ResultSet rs, int rowNum) throws SQLException {
        String fp = rs.getString("failure_party");
        return new OrderStore.OrderPointRow(
                rs.getObject("id", UUID.class),
                rs.getObject("order_id", UUID.class),
                rs.getShort("seq"),
                OrderPointType.valueOf(rs.getString("type")),
                rs.getShort("attempt_no"),
                rs.getObject("previous_point_id", UUID.class),
                rs.getObject("party_id", UUID.class),
                rs.getObject("location_id", UUID.class),
                rs.getString("address_text"),
                rs.getObject("lat", Double.class),
                rs.getObject("lng", Double.class),
                rs.getString("contact_name"),
                rs.getString("contact_phone"),
                OrderStore.fromTs(rs.getTimestamp("window_from")),
                OrderStore.fromTs(rs.getTimestamp("window_to")),
                OrderPointStatus.valueOf(rs.getString("status")),
                rs.getObject("trip_id", UUID.class),
                fp == null ? null : FailureParty.valueOf(fp));
    }

    private static OrderStore.OrderItemRow mapItem(ResultSet rs, int rowNum) throws SQLException {
        return new OrderStore.OrderItemRow(
                rs.getObject("id", UUID.class),
                rs.getObject("order_id", UUID.class),
                rs.getShort("seq"),
                rs.getString("sku"),
                rs.getString("name"),
                rs.getString("unit"),
                rs.getBigDecimal("quantity"),
                rs.getBigDecimal("weight_kg"),
                rs.getBigDecimal("volume_m3"));
    }
}
