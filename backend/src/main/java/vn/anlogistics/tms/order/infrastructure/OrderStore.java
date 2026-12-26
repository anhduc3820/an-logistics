package vn.anlogistics.tms.order.infrastructure;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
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
import vn.anlogistics.tms.shared.LockTimeout;

/** Đơn hàng ({@code ordering.orders}): đọc, khoá, ghi, trạng thái, khoá kỳ. Điểm và dòng hàng ở {@link OrderContentStore}. */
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

    static final String ORDER_COLUMNS = """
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

    static @Nullable Timestamp toTs(@Nullable Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    static @Nullable Instant fromTs(@Nullable Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }

    static OrderRow mapOrder(ResultSet rs, int rowNum) throws SQLException {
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
}
