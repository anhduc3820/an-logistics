package vn.anlogistics.tms.order.infrastructure;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.anlogistics.tms.order.domain.FailureParty;
import vn.anlogistics.tms.order.domain.OrderPointStatus;
import vn.anlogistics.tms.order.domain.OrderPointType;
import vn.anlogistics.tms.order.domain.OrderStatus;
import vn.anlogistics.tms.order.domain.OrderType;
import vn.anlogistics.tms.order.domain.SourceChannel;
import vn.anlogistics.tms.shared.AccessScope;
import vn.anlogistics.tms.shared.LockTimeout;
import vn.anlogistics.tms.shared.PageResult;

/** Kho dữ liệu cho {@code ordering.orders}, {@code ordering.order_points}, {@code ordering.order_items}. */
@Repository
public class OrderStore {

    public record OrderRow(
            UUID id,
            UUID companyId,
            @Nullable UUID branchId,
            String code,
            OrderType type,
            UUID customerId,
            @Nullable UUID contractId,
            @Nullable String customerRef,
            SourceChannel sourceChannel,
            @Nullable String requestedBy,
            @Nullable Instant requestedAt,
            @Nullable UUID requiredVehicleTypeId,
            @Nullable String requiredBodyType,
            @Nullable String cargoDescription,
            @Nullable BigDecimal totalWeightKg,
            @Nullable BigDecimal totalVolumeM3,
            @Nullable Integer totalPackages,
            @Nullable Integer totalPallets,
            boolean paperworkRequired,
            boolean paperworkReturnRequired,
            OrderStatus status,
            @Nullable UUID parentOrderId,
            @Nullable UUID returnOfOrderId,
            @Nullable Instant cancelledAt,
            @Nullable String cancelReasonCode,
            boolean lateCancel,
            @Nullable String notes,
            Instant createdAt,
            Instant updatedAt,
            long version) {}

    public record OrderPointRow(
            UUID id,
            UUID orderId,
            short seq,
            OrderPointType type,
            short attemptNo,
            @Nullable UUID previousPointId,
            @Nullable UUID partyId,
            @Nullable UUID locationId,
            @Nullable String addressText,
            @Nullable Double lat,
            @Nullable Double lng,
            @Nullable String contactName,
            @Nullable String contactPhone,
            @Nullable Instant windowFrom,
            @Nullable Instant windowTo,
            OrderPointStatus status,
            @Nullable UUID tripId,
            @Nullable FailureParty failureParty) {}

    public record OrderItemRow(
            UUID id,
            UUID orderId,
            short seq,
            @Nullable String sku,
            String name,
            String unit,
            BigDecimal quantity,
            @Nullable BigDecimal weightKg,
            @Nullable BigDecimal volumeM3) {}

    public record SearchCriteria(
            @Nullable String query,
            @Nullable OrderStatus status,
            @Nullable UUID customerId,
            @Nullable UUID branchId,
            @Nullable Instant fromDate,
            @Nullable Instant toDate) {}

    private static final String ORDER_COLUMNS = """
            id, company_id, branch_id, code, type, customer_id, contract_id, customer_ref,
            source_channel, requested_by, requested_at, required_vehicle_type_id, required_body_type,
            cargo_description, total_weight_kg, total_volume_m3, total_packages, total_pallets,
            paperwork_required, paperwork_return_required, status, parent_order_id, return_of_order_id,
            cancelled_at, cancel_reason_code, late_cancel, notes, created_at, updated_at, version""";

    private final JdbcClient jdbc;

    public OrderStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insertOrder(OrderRow order, @Nullable UUID actorId) {
        jdbc.sql("""
                        insert into ordering.orders (
                            id, company_id, created_at, created_by, updated_at, updated_by, version,
                            branch_id, code, type, customer_id, contract_id, customer_ref,
                            source_channel, requested_by, requested_at, required_vehicle_type_id, required_body_type,
                            cargo_description, total_weight_kg, total_volume_m3, total_packages, total_pallets,
                            paperwork_required, paperwork_return_required, status, parent_order_id, return_of_order_id,
                            cancelled_at, cancel_reason_code, late_cancel, notes
                        ) values (
                            :id, :companyId, :createdAt, :actorId, :updatedAt, :actorId, 0,
                            :branchId, :code, :type, :customerId, :contractId, :customerRef,
                            :sourceChannel, :requestedBy, :requestedAt, :requiredVehicleTypeId, :requiredBodyType,
                            :cargoDescription, :totalWeightKg, :totalVolumeM3, :totalPackages, :totalPallets,
                            :paperworkRequired, :paperworkReturnRequired, :status, :parentOrderId, :returnOfOrderId,
                            :cancelledAt, :cancelReasonCode, :lateCancel, :notes
                        )""")
                .param("id", order.id())
                .param("companyId", order.companyId())
                .param("createdAt", Timestamp.from(order.createdAt()))
                .param("updatedAt", Timestamp.from(order.updatedAt()))
                .param("actorId", actorId)
                .param("branchId", order.branchId())
                .param("code", order.code())
                .param("type", order.type().name())
                .param("customerId", order.customerId())
                .param("contractId", order.contractId())
                .param("customerRef", order.customerRef())
                .param("sourceChannel", order.sourceChannel().name())
                .param("requestedBy", order.requestedBy())
                .param("requestedAt", toTs(order.requestedAt()))
                .param("requiredVehicleTypeId", order.requiredVehicleTypeId())
                .param("requiredBodyType", order.requiredBodyType())
                .param("cargoDescription", order.cargoDescription())
                .param("totalWeightKg", order.totalWeightKg())
                .param("totalVolumeM3", order.totalVolumeM3())
                .param("totalPackages", order.totalPackages())
                .param("totalPallets", order.totalPallets())
                .param("paperworkRequired", order.paperworkRequired())
                .param("paperworkReturnRequired", order.paperworkReturnRequired())
                .param("status", order.status().name())
                .param("parentOrderId", order.parentOrderId())
                .param("returnOfOrderId", order.returnOfOrderId())
                .param("cancelledAt", toTs(order.cancelledAt()))
                .param("cancelReasonCode", order.cancelReasonCode())
                .param("lateCancel", order.lateCancel())
                .param("notes", order.notes())
                .update();
    }

    public void insertPoints(UUID companyId, List<OrderPointRow> points, Instant now, UUID actorId) {
        for (OrderPointRow p : points) {
            insertPoint(companyId, p, now, actorId);
        }
    }

    public void insertPoint(UUID companyId, OrderPointRow p, Instant now, @Nullable UUID actorId) {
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
                .param("windowFrom", toTs(p.windowFrom()))
                .param("windowTo", toTs(p.windowTo()))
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

    public void insertItems(UUID companyId, List<OrderItemRow> items, Instant now, @Nullable UUID actorId) {
        for (OrderItemRow item : items) {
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

    public Optional<OrderRow> findById(UUID companyId, UUID orderId) {
        return jdbc.sql("select " + ORDER_COLUMNS + " from ordering.orders where company_id = :companyId and id = :id")
                .param("companyId", companyId)
                .param("id", orderId)
                .query(OrderStore::mapOrder)
                .optional();
    }

    /** Có đơn trả còn hiệu lực trỏ về đơn này. */
    public boolean hasReturnOrder(UUID companyId, UUID orderId) {
        return jdbc.sql("""
                        select exists (
                            select 1 from ordering.orders
                            where company_id = :companyId and return_of_order_id = :id and status <> 'CANCELLED')""")
                .param("companyId", companyId)
                .param("id", orderId)
                .query(Boolean.class)
                .single();
    }

    /** Như {@link #findReturnOrderIds} nhưng bỏ đơn trả đã huỷ. */
    public List<UUID> findActiveReturnOrderIds(UUID companyId, UUID orderId) {
        return jdbc.sql("""
                        select id from ordering.orders
                        where company_id = :companyId and return_of_order_id = :orderId and status <> 'CANCELLED'""")
                .param("companyId", companyId)
                .param("orderId", orderId)
                .query(UUID.class)
                .list();
    }

    public Optional<OrderRow> findByIdForUpdate(UUID companyId, UUID orderId) {
        return jdbc.sql("select " + ORDER_COLUMNS
                        + " from ordering.orders where company_id = :companyId and id = :id for update")
                .param("companyId", companyId)
                .param("id", orderId)
                .query(OrderStore::mapOrder)
                .optional();
    }

    /** Khoá nhiều đơn theo thứ tự mã để hai chuyến xếp cùng các đơn không khoá chéo nhau. */
    public List<OrderRow> lockAll(UUID companyId, Collection<UUID> orderIds) {
        if (orderIds.isEmpty()) {
            return List.of();
        }
        jdbc.sql(LockTimeout.SET_FOR_TRANSACTION).query(String.class).single();
        return jdbc.sql("select " + ORDER_COLUMNS
                        + " from ordering.orders where company_id = :companyId and id in (:ids) order by id for update")
                .param("companyId", companyId)
                .param("ids", orderIds)
                .query(OrderStore::mapOrder)
                .list();
    }

    public List<UUID> findReturnOrderIds(UUID companyId, UUID orderId) {
        return jdbc.sql("""
                        select id from ordering.orders
                        where company_id = :companyId and return_of_order_id = :orderId
                        order by created_at asc""")
                .param("companyId", companyId)
                .param("orderId", orderId)
                .query(UUID.class)
                .list();
    }

    /** Đọc từng dòng theo con trỏ (không nạp cả danh sách vào bộ nhớ); gọi trong giao dịch. */
    public int streamForExport(
            UUID companyId,
            SearchCriteria criteria,
            AccessScope scope,
            int limit,
            java.util.function.Consumer<OrderRow> sink) {
        var where = new StringBuilder(" where company_id = :companyId ");
        var params = new HashMap<String, Object>();
        params.put("companyId", companyId);
        appendCriteria(where, params, criteria, scope);
        params.put("limit", limit);
        int[] count = {0};
        try (var stream = applyParams(
                jdbc.sql("select " + ORDER_COLUMNS + " from ordering.orders" + where
                        + " order by created_at desc, id desc limit :limit"),
                params)
                .withFetchSize(500)
                .query(OrderStore::mapOrder)
                .stream()) {
            stream.forEach(row -> {
                sink.accept(row);
                count[0]++;
            });
        }
        return count[0];
    }

    /** Điểm còn hiệu lực: bỏ điểm đã bị gỡ khi sửa đơn ({@code CANCELLED}, Đ-35). */
    public record WaitingRow(
            UUID id,
            String code,
            String status,
            UUID customerId,
            @Nullable String cargoDescription,
            @Nullable BigDecimal totalWeightKg,
            @Nullable BigDecimal totalVolumeM3,
            @Nullable Integer totalPallets,
            @Nullable String pickupAddress,
            @Nullable UUID pickupLocationId,
            @Nullable String deliveryAddress,
            @Nullable UUID deliveryLocationId) {}

    public List<UUID> findIdsByCode(UUID companyId, String fragment) {
        // position thay cho ilike để % và _ người dùng gõ được hiểu là ký tự thường
        return jdbc.sql("""
                        select id from ordering.orders
                        where company_id = :companyId and position(lower(:fragment) in lower(code)) > 0""")
                .param("companyId", companyId)
                .param("fragment", fragment)
                .query(UUID.class)
                .list();
    }

    /** Điều kiện chung của danh sách và số đơn chờ, để hai con số không lệch nhau. */
    private static final String WAITING = """
                        where o.company_id = :companyId
                          and (o.status in ('UNASSIGNED','RESCHEDULED')
                               or (o.status in ('PICKING_UP','IN_TRANSIT','PARTIALLY_DONE')
                                   and exists (select 1 from ordering.order_points w
                                               where w.order_id = o.id and w.status = 'UNPLANNED')
                                   and (exists (select 1 from ordering.order_points g
                                                where g.order_id = o.id and g.type = 'PICKUP'
                                                  and g.status in ('DONE','DONE_WITH_ISSUES'))
                                        or not exists (select 1 from ordering.order_points f
                                                       where f.order_id = o.id and f.type = 'PICKUP'
                                                         and f.status = 'FAILED'
                                                         and not exists (select 1 from ordering.order_points n
                                                                         where n.previous_point_id = f.id
                                                                           and n.status <> 'CANCELLED')))))
                          and not exists (select 1 from ordering.orders c where c.parent_order_id = o.id)
                        """;

    public long countWaiting(UUID companyId) {
        return jdbc.sql("select count(*) from ordering.orders o\n" + WAITING)
                .param("companyId", companyId)
                .query(Long.class)
                .single();
    }

    /**
     * Đơn chờ điều phối, kèm địa chỉ điểm lấy đầu và điểm giao cuối; điểm đang chờ xếp được ưu tiên hiện. Gồm cả đơn đã
     * chạy dở mà còn điểm chưa thuộc chuyến (Đ-60), trừ khi mới lấy hàng thất bại và chưa hẹn lại.
     */
    public List<WaitingRow> findWaiting(UUID companyId, int limit) {
        return jdbc.sql("""
                        select o.id, o.code, o.status, o.customer_id, o.cargo_description, o.total_weight_kg,
                               o.total_volume_m3, o.total_pallets, p.address_text as pickup_address,
                               p.location_id as pickup_location, d.address_text as delivery_address,
                               d.location_id as delivery_location
                        from ordering.orders o
                        left join lateral (
                            select address_text, location_id from ordering.order_points
                            where order_id = o.id and type = 'PICKUP' and status <> 'CANCELLED'
                            order by status = 'UNPLANNED' desc, seq, attempt_no desc limit 1) p on true
                        left join lateral (
                            select address_text, location_id from ordering.order_points
                            where order_id = o.id and type = 'DELIVERY' and status <> 'CANCELLED'
                            order by status = 'UNPLANNED' desc, seq desc, attempt_no desc limit 1) d on true
                        """ + WAITING + """
                        order by o.created_at, o.id
                        limit :limit""")
                .param("companyId", companyId)
                .param("limit", limit)
                .query((rs, rowNum) -> new WaitingRow(
                        rs.getObject("id", UUID.class),
                        rs.getString("code"),
                        rs.getString("status"),
                        rs.getObject("customer_id", UUID.class),
                        rs.getString("cargo_description"),
                        rs.getBigDecimal("total_weight_kg"),
                        rs.getBigDecimal("total_volume_m3"),
                        rs.getObject("total_pallets", Integer.class),
                        rs.getString("pickup_address"),
                        rs.getObject("pickup_location", UUID.class),
                        rs.getString("delivery_address"),
                        rs.getObject("delivery_location", UUID.class)))
                .list();
    }

    public List<OrderPointRow> findPoints(UUID companyId, UUID orderId) {
        return findAllPoints(companyId, orderId).stream()
                .filter(p -> p.status() != OrderPointStatus.CANCELLED)
                .toList();
    }

    public List<OrderPointRow> findAllPoints(UUID companyId, UUID orderId) {
        return jdbc.sql("""
                        select id, order_id, seq, type, attempt_no, previous_point_id, party_id, location_id,
                               address_text, ST_Y(geo::geometry) as lat, ST_X(geo::geometry) as lng,
                               contact_name, contact_phone, window_from, window_to, status, trip_id, failure_party
                        from ordering.order_points
                        where company_id = :companyId and order_id = :orderId
                        order by seq asc, attempt_no asc""")
                .param("companyId", companyId)
                .param("orderId", orderId)
                .query(OrderStore::mapPoint)
                .list();
    }

    public List<OrderItemRow> findItems(UUID companyId, UUID orderId) {
        return jdbc.sql("""
                        select id, order_id, seq, sku, name, unit, quantity, weight_kg, volume_m3
                        from ordering.order_items
                        where company_id = :companyId and order_id = :orderId and archived_at is null
                        order by seq asc""")
                .param("companyId", companyId)
                .param("orderId", orderId)
                .query(OrderStore::mapItem)
                .list();
    }

    public int updateOrder(OrderRow order, long expectedVersion, Instant now, UUID actorId) {
        return jdbc.sql("""
                        update ordering.orders
                        set branch_id = :branchId,
                            contract_id = :contractId,
                            customer_ref = :customerRef,
                            source_channel = :sourceChannel,
                            requested_by = :requestedBy,
                            requested_at = :requestedAt,
                            required_vehicle_type_id = :requiredVehicleTypeId,
                            required_body_type = :requiredBodyType,
                            cargo_description = :cargoDescription,
                            total_weight_kg = :totalWeightKg,
                            total_volume_m3 = :totalVolumeM3,
                            total_packages = :totalPackages,
                            total_pallets = :totalPallets,
                            notes = :notes,
                            updated_at = :now,
                            updated_by = :actorId,
                            version = version + 1
                        where company_id = :companyId and id = :id and version = :expectedVersion""")
                .param("companyId", order.companyId())
                .param("id", order.id())
                .param("expectedVersion", expectedVersion)
                .param("branchId", order.branchId())
                .param("contractId", order.contractId())
                .param("customerRef", order.customerRef())
                .param("sourceChannel", order.sourceChannel().name())
                .param("requestedBy", order.requestedBy())
                .param("requestedAt", toTs(order.requestedAt()))
                .param("requiredVehicleTypeId", order.requiredVehicleTypeId())
                .param("requiredBodyType", order.requiredBodyType())
                .param("cargoDescription", order.cargoDescription())
                .param("totalWeightKg", order.totalWeightKg())
                .param("totalVolumeM3", order.totalVolumeM3())
                .param("totalPackages", order.totalPackages())
                .param("totalPallets", order.totalPallets())
                .param("notes", order.notes())
                .param("now", Timestamp.from(now))
                .param("actorId", actorId)
                .update();
    }

    /** Ghi đè nội dung một điểm của đơn chưa vào chuyến (Đ-35: không xoá dòng). */
    public void updatePoint(UUID companyId, OrderPointRow p, Instant now, UUID actorId) {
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
                .param("windowFrom", toTs(p.windowFrom()))
                .param("windowTo", toTs(p.windowTo()))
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

    public void updateItem(UUID companyId, OrderItemRow item, Instant now, UUID actorId) {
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

    public boolean hasChildOrders(UUID companyId, UUID parentOrderId) {
        Boolean exists = jdbc.sql("""
                        select exists(
                            select 1 from ordering.orders
                            where company_id = :companyId and parent_order_id = :parentId and status <> 'CANCELLED'
                        )""")
                .param("companyId", companyId)
                .param("parentId", parentOrderId)
                .query(Boolean.class)
                .single();
        return Boolean.TRUE.equals(exists);
    }

    public List<OrderRow> findChildOrders(UUID companyId, UUID parentOrderId) {
        return jdbc.sql(
                        "select " + ORDER_COLUMNS
                                + " from ordering.orders where company_id = :companyId and parent_order_id = :parentId order by created_at asc")
                .param("companyId", companyId)
                .param("parentId", parentOrderId)
                .query(OrderStore::mapOrder)
                .list();
    }

    public void updateStatus(UUID companyId, UUID orderId, OrderStatus status, Instant now, @Nullable UUID actorId) {
        jdbc.sql("""
                        update ordering.orders
                        set status = :status, updated_at = :now, updated_by = :actorId, version = version + 1
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", orderId)
                .param("status", status.name())
                .param("now", Timestamp.from(now))
                .param("actorId", actorId)
                .update();
    }

    public int markCancelled(
            UUID companyId,
            UUID orderId,
            long expectedVersion,
            String reasonCode,
            boolean lateCancel,
            Instant now,
            UUID actorId) {
        return jdbc.sql("""
                        update ordering.orders
                        set status = 'CANCELLED',
                            cancelled_at = :now,
                            cancel_reason_code = :reasonCode,
                            late_cancel = :lateCancel,
                            updated_at = :now,
                            updated_by = :actorId,
                            version = version + 1
                        where company_id = :companyId and id = :id and version = :expectedVersion""")
                .param("companyId", companyId)
                .param("id", orderId)
                .param("expectedVersion", expectedVersion)
                .param("reasonCode", reasonCode)
                .param("lateCancel", lateCancel)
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

    public PageResult<OrderRow> search(
            UUID companyId, SearchCriteria criteria, AccessScope scope, int page, int size, String sort) {
        var where = new StringBuilder(" where company_id = :companyId ");
        var params = new HashMap<String, Object>();
        params.put("companyId", companyId);
        appendCriteria(where, params, criteria, scope);

        Long total = applyParams(jdbc.sql("select count(*) from ordering.orders" + where), params)
                .query(Long.class)
                .single();

        int offset = Math.max(0, page) * size;
        params.put("limit", size);
        params.put("offset", offset);
        List<OrderRow> rows = applyParams(
                        jdbc.sql("select " + ORDER_COLUMNS + " from ordering.orders" + where + " order by "
                                + orderBy(sort) + " limit :limit offset :offset"),
                        params)
                .query(OrderStore::mapOrder)
                .list();
        return new PageResult<>(rows, page, size, total == null ? 0L : total);
    }

    /** Chỉ nhận các giá trị cố định, không ghép chuỗi người dùng vào SQL. */
    private static String orderBy(String sort) {
        return switch (sort) {
            case "createdAt,asc" -> "created_at asc, id asc";
            case "code,asc" -> "code asc";
            case "code,desc" -> "code desc";
            default -> "created_at desc, id desc";
        };
    }

    private static void appendCriteria(
            StringBuilder where, Map<String, Object> params, SearchCriteria c, AccessScope scope) {
        if (scope.isBranchRestricted() && scope.branchIds() != null) {
            var branchList = new ArrayList<>(scope.branchIds());
            where.append(" and (branch_id is null or branch_id = any(:scopeBranches)) ");
            params.put("scopeBranches", branchList.toArray(UUID[]::new));
        }
        if (c.query() != null && !c.query().isBlank()) {
            where.append(" and (code ilike :q or customer_ref ilike :q) ");
            params.put("q", "%" + c.query().trim() + "%");
        }
        if (c.status() != null) {
            where.append(" and status = :status ");
            params.put("status", c.status().name());
        }
        if (c.customerId() != null) {
            where.append(" and customer_id = :customerId ");
            params.put("customerId", c.customerId());
        }
        if (c.branchId() != null) {
            where.append(" and branch_id = :branchId ");
            params.put("branchId", c.branchId());
        }
        if (c.fromDate() != null) {
            where.append(" and created_at >= :fromDate ");
            params.put("fromDate", Timestamp.from(c.fromDate()));
        }
        if (c.toDate() != null) {
            where.append(" and created_at <= :toDate ");
            params.put("toDate", Timestamp.from(c.toDate()));
        }
    }

    private static JdbcClient.StatementSpec applyParams(JdbcClient.StatementSpec spec, Map<String, Object> params) {
        JdbcClient.StatementSpec current = spec;
        for (var entry : params.entrySet()) {
            current = current.param(entry.getKey(), entry.getValue());
        }
        return current;
    }

    private static @Nullable Timestamp toTs(@Nullable Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private static @Nullable Instant fromTs(@Nullable Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }

    private static OrderRow mapOrder(ResultSet rs, int rowNum) throws SQLException {
        return new OrderRow(
                rs.getObject("id", UUID.class),
                rs.getObject("company_id", UUID.class),
                rs.getObject("branch_id", UUID.class),
                rs.getString("code"),
                OrderType.valueOf(rs.getString("type")),
                rs.getObject("customer_id", UUID.class),
                rs.getObject("contract_id", UUID.class),
                rs.getString("customer_ref"),
                SourceChannel.valueOf(rs.getString("source_channel")),
                rs.getString("requested_by"),
                fromTs(rs.getTimestamp("requested_at")),
                rs.getObject("required_vehicle_type_id", UUID.class),
                rs.getString("required_body_type"),
                rs.getString("cargo_description"),
                rs.getBigDecimal("total_weight_kg"),
                rs.getBigDecimal("total_volume_m3"),
                rs.getObject("total_packages", Integer.class),
                rs.getObject("total_pallets", Integer.class),
                rs.getBoolean("paperwork_required"),
                rs.getBoolean("paperwork_return_required"),
                OrderStatus.valueOf(rs.getString("status")),
                rs.getObject("parent_order_id", UUID.class),
                rs.getObject("return_of_order_id", UUID.class),
                fromTs(rs.getTimestamp("cancelled_at")),
                rs.getString("cancel_reason_code"),
                rs.getBoolean("late_cancel"),
                rs.getString("notes"),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant(),
                rs.getLong("version"));
    }

    private static OrderPointRow mapPoint(ResultSet rs, int rowNum) throws SQLException {
        String fp = rs.getString("failure_party");
        return new OrderPointRow(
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
                fromTs(rs.getTimestamp("window_from")),
                fromTs(rs.getTimestamp("window_to")),
                OrderPointStatus.valueOf(rs.getString("status")),
                rs.getObject("trip_id", UUID.class),
                fp == null ? null : FailureParty.valueOf(fp));
    }

    /** Đơn thuộc ít nhất một kỳ đối soát đang chốt (BR-24, Đ-43). */
    public boolean isPeriodLocked(UUID companyId, UUID orderId) {
        return jdbc.sql("""
                        select coalesce(cardinality(locked_period_ids), 0) > 0
                        from ordering.orders where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", orderId)
                .query(Boolean.class)
                .optional()
                .orElse(false);
    }

    public void lockOrdersForPeriod(UUID companyId, UUID periodId, List<UUID> orderIds) {
        if (orderIds.isEmpty()) {
            return;
        }
        jdbc.sql("""
                        update ordering.orders
                        set locked_period_ids = array_append(array_remove(locked_period_ids, :periodId), :periodId)
                        where company_id = :companyId and id in (:orderIds)""")
                .param("periodId", periodId)
                .param("companyId", companyId)
                .param("orderIds", orderIds)
                .update();
    }

    public void unlockOrdersForPeriod(UUID companyId, UUID periodId, List<UUID> orderIds) {
        if (orderIds.isEmpty()) {
            return;
        }
        jdbc.sql("""
                        update ordering.orders
                        set locked_period_ids = array_remove(locked_period_ids, :periodId)
                        where company_id = :companyId and id in (:orderIds)""")
                .param("periodId", periodId)
                .param("companyId", companyId)
                .param("orderIds", orderIds)
                .update();
    }

    private static OrderItemRow mapItem(ResultSet rs, int rowNum) throws SQLException {
        return new OrderItemRow(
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
