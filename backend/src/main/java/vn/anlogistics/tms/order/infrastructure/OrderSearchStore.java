package vn.anlogistics.tms.order.infrastructure;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.anlogistics.tms.order.domain.OrderStatus;
import vn.anlogistics.tms.shared.AccessScope;
import vn.anlogistics.tms.shared.LikePattern;
import vn.anlogistics.tms.shared.PageResult;

/** Tìm, xuất và liệt kê đơn chờ xếp chuyến. Chỉ đọc. */
@Repository
public class OrderSearchStore {

    private final JdbcClient jdbc;

    OrderSearchStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record SearchCriteria(
            @Nullable String query,
            @Nullable OrderStatus status,
            @Nullable UUID customerId,
            @Nullable UUID branchId,
            @Nullable Instant fromDate,
            @Nullable Instant toDate) {}

    /** Đọc từng dòng theo con trỏ (không nạp cả danh sách vào bộ nhớ); gọi trong giao dịch. */
    public int streamForExport(
            UUID companyId,
            SearchCriteria criteria,
            AccessScope scope,
            int limit,
            java.util.function.Consumer<OrderStore.OrderRow> sink) {
        var where = new StringBuilder(" where company_id = :companyId ");
        var params = new HashMap<String, Object>();
        params.put("companyId", companyId);
        appendCriteria(where, params, criteria, scope);
        params.put("limit", limit);
        int[] count = {0};
        try (var stream = applyParams(
                jdbc.sql("select " + OrderStore.ORDER_COLUMNS + " from ordering.orders" + where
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

    public PageResult<OrderStore.OrderRow> search(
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
        List<OrderStore.OrderRow> rows = applyParams(
                        jdbc.sql("select " + OrderStore.ORDER_COLUMNS + " from ordering.orders" + where + " order by "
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
            params.put("q", LikePattern.contains(c.query()));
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
}
