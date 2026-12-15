package vn.anlogistics.tms.order.infrastructure;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;
import vn.anlogistics.tms.order.domain.RecurrenceSchedule;
import vn.anlogistics.tms.order.domain.RecurringTemplate;

/** Kho dữ liệu cho {@code ordering.recurring_orders} và {@code ordering.recurring_order_runs} (ORD-06, Đ-49). */
@Repository
public class RecurringOrderStore {

    public record RecurringRow(
            UUID id,
            UUID companyId,
            String name,
            UUID customerId,
            @Nullable UUID contractId,
            RecurringTemplate template,
            RecurrenceSchedule schedule,
            @Nullable Instant pausedAt,
            @Nullable Instant archivedAt,
            @Nullable UUID createdBy,
            Instant createdAt,
            Instant updatedAt,
            long version) {}

    public record RunRow(
            UUID id,
            UUID recurringOrderId,
            LocalDate pickupDate,
            @Nullable UUID orderId,
            @Nullable String errorCode) {}

    private static final String COLUMNS = """
            id, company_id, name, customer_id, contract_id, template, weekdays, valid_from, valid_to,
            skip_dates, paused_at, archived_at, created_by, created_at, updated_at, version""";

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public RecurringOrderStore(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public void insert(RecurringRow row, @Nullable UUID actorId) {
        jdbc.sql("""
                        insert into ordering.recurring_orders (
                            id, company_id, created_at, created_by, updated_at, updated_by, version,
                            name, customer_id, contract_id, template, weekdays, valid_from, valid_to, skip_dates)
                        values (:id, :companyId, :now, :actor, :now, :actor, 0,
                            :name, :customerId, :contractId, cast(:template as jsonb),
                            cast(:weekdays as smallint[]), :validFrom, :validTo, cast(:skipDates as date[]))""")
                .param("id", row.id())
                .param("companyId", row.companyId())
                .param("now", Timestamp.from(row.createdAt()))
                .param("actor", actorId)
                .param("name", row.name())
                .param("customerId", row.customerId())
                .param("contractId", row.contractId())
                .param("template", json.writeValueAsString(row.template()))
                .param("weekdays", arrayLiteral(row.schedule().weekdays()))
                .param("validFrom", row.schedule().validFrom())
                .param("validTo", row.schedule().validTo())
                .param("skipDates", arrayLiteral(row.schedule().skipDates()))
                .update();
    }

    /** Sửa mẫu; {@code false} nếu {@code version} đã đổi (409 {@code VERSION_CONFLICT}). Không động tới đơn đã sinh. */
    public boolean update(RecurringRow row, long expectedVersion, @Nullable UUID actorId, Instant now) {
        return jdbc.sql("""
                                update ordering.recurring_orders set
                                    name = :name, customer_id = :customerId, contract_id = :contractId,
                                    template = cast(:template as jsonb), weekdays = cast(:weekdays as smallint[]),
                                    valid_from = :validFrom, valid_to = :validTo,
                                    skip_dates = cast(:skipDates as date[]),
                                    updated_at = :now, updated_by = :actor, version = version + 1
                                where id = :id and company_id = :companyId and version = :version
                                  and archived_at is null""")
                        .param("id", row.id())
                        .param("companyId", row.companyId())
                        .param("version", expectedVersion)
                        .param("name", row.name())
                        .param("customerId", row.customerId())
                        .param("contractId", row.contractId())
                        .param("template", json.writeValueAsString(row.template()))
                        .param("weekdays", arrayLiteral(row.schedule().weekdays()))
                        .param("validFrom", row.schedule().validFrom())
                        .param("validTo", row.schedule().validTo())
                        .param("skipDates", arrayLiteral(row.schedule().skipDates()))
                        .param("now", Timestamp.from(now))
                        .param("actor", actorId)
                        .update()
                == 1;
    }

    public enum StateChange {
        PAUSE("paused_at = :now", "paused_at is null and archived_at is null"),
        RESUME("paused_at = null", "paused_at is not null and archived_at is null"),
        ARCHIVE("archived_at = :now", "archived_at is null");

        private final String set;
        private final String guard;

        StateChange(String set, String guard) {
            this.set = set;
            this.guard = guard;
        }
    }

    /** Tạm dừng, chạy lại hoặc lưu trữ; {@code false} nếu sai phiên bản hoặc sai trạng thái hiện tại. */
    public boolean changeState(
            UUID companyId, UUID id, long expectedVersion, StateChange change, @Nullable UUID actorId, Instant now) {
        return jdbc.sql("update ordering.recurring_orders set " + change.set
                                + ", updated_at = :now, updated_by = :actor, version = version + 1"
                                + " where id = :id and company_id = :companyId and version = :version and "
                                + change.guard)
                        .param("id", id)
                        .param("companyId", companyId)
                        .param("version", expectedVersion)
                        .param("now", Timestamp.from(now))
                        .param("actor", actorId)
                        .update()
                == 1;
    }

    public Optional<RecurringRow> find(UUID companyId, UUID id) {
        return jdbc.sql("select " + COLUMNS + " from ordering.recurring_orders where company_id = :c and id = :id")
                .param("c", companyId)
                .param("id", id)
                .query(this::mapRow)
                .optional();
    }

    public List<RecurringRow> list(UUID companyId, boolean includeArchived) {
        return jdbc.sql("select " + COLUMNS + " from ordering.recurring_orders where company_id = :c"
                        + (includeArchived ? "" : " and archived_at is null")
                        + " order by name, id")
                .param("c", companyId)
                .query(this::mapRow)
                .list();
    }

    /** Mẫu đang chạy (chưa tạm dừng, chưa lưu trữ) có hiệu lực giao với {@code [from, to]}, mọi công ty (việc nền). */
    public List<RecurringRow> findActiveOverlapping(LocalDate from, LocalDate to) {
        return jdbc.sql("select " + COLUMNS + """
                         from ordering.recurring_orders
                        where archived_at is null and paused_at is null
                          and valid_from <= :to and (valid_to is null or valid_to >= :from)
                        order by company_id, id""")
                .param("from", from)
                .param("to", to)
                .query(this::mapRow)
                .list();
    }

    // ---- lần chạy (BR-31, BR-32) ----

    /** Giữ chỗ (mẫu, ngày); {@code false} nếu đã có dòng (chạy lại hoặc máy khác đã giữ). */
    public boolean reserveRun(UUID companyId, UUID runId, UUID recurringId, LocalDate pickupDate, Instant now) {
        return jdbc.sql("""
                                insert into ordering.recurring_order_runs
                                    (id, company_id, created_at, updated_at, recurring_order_id, pickup_date)
                                values (:id, :c, :now, :now, :r, :d)
                                on conflict (recurring_order_id, pickup_date) do nothing""")
                        .param("id", runId)
                        .param("c", companyId)
                        .param("now", Timestamp.from(now))
                        .param("r", recurringId)
                        .param("d", pickupDate)
                        .update()
                == 1;
    }

    public Optional<RunRow> findRun(UUID recurringId, LocalDate pickupDate) {
        return jdbc.sql("""
                        select id, recurring_order_id, pickup_date, order_id, error_code
                          from ordering.recurring_order_runs
                         where recurring_order_id = :r and pickup_date = :d""")
                .param("r", recurringId)
                .param("d", pickupDate)
                .query(RecurringOrderStore::mapRun)
                .optional();
    }

    /** Khoá dòng lần chạy để hai máy không cùng thử lại một dòng. */
    public Optional<RunRow> lockRun(UUID recurringId, LocalDate pickupDate) {
        return jdbc.sql("""
                        select id, recurring_order_id, pickup_date, order_id, error_code
                          from ordering.recurring_order_runs
                         where recurring_order_id = :r and pickup_date = :d
                           for update""")
                .param("r", recurringId)
                .param("d", pickupDate)
                .query(RecurringOrderStore::mapRun)
                .optional();
    }

    public void markRunCreated(UUID runId, UUID orderId, Instant now) {
        jdbc.sql("""
                        update ordering.recurring_order_runs
                           set order_id = :o, error_code = null, updated_at = :now, version = version + 1
                         where id = :id""")
                .param("id", runId)
                .param("o", orderId)
                .param("now", Timestamp.from(now))
                .update();
    }

    public void markRunFailed(UUID runId, String errorCode, Instant now) {
        jdbc.sql("""
                        update ordering.recurring_order_runs
                           set error_code = :e, updated_at = :now, version = version + 1
                         where id = :id""")
                .param("id", runId)
                .param("e", errorCode)
                .param("now", Timestamp.from(now))
                .update();
    }

    public List<RunRow> findRuns(UUID recurringId, LocalDate from, LocalDate to) {
        return jdbc.sql("""
                        select id, recurring_order_id, pickup_date, order_id, error_code
                          from ordering.recurring_order_runs
                         where recurring_order_id = :r and pickup_date between :from and :to
                         order by pickup_date""")
                .param("r", recurringId)
                .param("from", from)
                .param("to", to)
                .query(RecurringOrderStore::mapRun)
                .list();
    }

    /** Lần chạy lỗi gần nhất còn chưa sinh được đơn của từng mẫu trong công ty (màn danh sách mẫu, BR-32). */
    public java.util.Map<UUID, RunRow> findOpenErrors(UUID companyId) {
        var map = new java.util.HashMap<UUID, RunRow>();
        jdbc.sql("""
                        select distinct on (recurring_order_id)
                               id, recurring_order_id, pickup_date, order_id, error_code
                          from ordering.recurring_order_runs
                         where company_id = :c and order_id is null and error_code is not null
                         order by recurring_order_id, pickup_date desc""")
                .param("c", companyId)
                .query(RecurringOrderStore::mapRun)
                .list()
                .forEach(r -> map.put(r.recurringOrderId(), r));
        return map;
    }

    /** Các lần chạy gần đây của một mẫu (màn mẫu đơn hiện lỗi, BR-32). */
    public List<RunRow> findRecentRuns(UUID recurringId, int limit) {
        return jdbc.sql("""
                        select id, recurring_order_id, pickup_date, order_id, error_code
                          from ordering.recurring_order_runs
                         where recurring_order_id = :r
                         order by pickup_date desc limit :limit""")
                .param("r", recurringId)
                .param("limit", limit)
                .query(RecurringOrderStore::mapRun)
                .list();
    }

    /** Đơn nào sinh từ mẫu nào, cho các đơn đã cho (danh sách và chi tiết đơn đánh dấu "định kỳ"). */
    public java.util.Map<UUID, UUID> findRecurringLinks(UUID companyId, java.util.Collection<UUID> orderIds) {
        var map = new java.util.HashMap<UUID, UUID>();
        if (orderIds.isEmpty()) {
            return map;
        }
        jdbc.sql("""
                        select order_id, recurring_order_id from ordering.recurring_order_runs
                         where company_id = :c and order_id in (:ids)""")
                .param("c", companyId)
                .param("ids", orderIds)
                .query((rs, n) ->
                        map.put(rs.getObject("order_id", UUID.class), rs.getObject("recurring_order_id", UUID.class)))
                .list();
        return map;
    }

    // ---- ánh xạ ----

    private RecurringRow mapRow(ResultSet rs, int n) throws SQLException {
        var template = json.readValue(rs.getString("template"), RecurringTemplate.class);
        var weekdays = new TreeSet<Integer>();
        for (Object o : (Object[]) rs.getArray("weekdays").getArray()) {
            weekdays.add(((Number) o).intValue());
        }
        var schedule = new RecurrenceSchedule(
                weekdays,
                rs.getObject("valid_from", LocalDate.class),
                rs.getObject("valid_to", LocalDate.class),
                dates(rs.getArray("skip_dates")));
        return new RecurringRow(
                rs.getObject("id", UUID.class),
                rs.getObject("company_id", UUID.class),
                rs.getString("name"),
                rs.getObject("customer_id", UUID.class),
                rs.getObject("contract_id", UUID.class),
                template,
                schedule,
                instant(rs, "paused_at"),
                instant(rs, "archived_at"),
                rs.getObject("created_by", UUID.class),
                instant(rs, "created_at"),
                instant(rs, "updated_at"),
                rs.getLong("version"));
    }

    private static RunRow mapRun(ResultSet rs, int n) throws SQLException {
        return new RunRow(
                rs.getObject("id", UUID.class),
                rs.getObject("recurring_order_id", UUID.class),
                rs.getObject("pickup_date", LocalDate.class),
                rs.getObject("order_id", UUID.class),
                rs.getString("error_code"));
    }

    private static Set<LocalDate> dates(Array array) throws SQLException {
        var out = new TreeSet<LocalDate>();
        for (Object o : (Object[]) array.getArray()) {
            out.add(((java.sql.Date) o).toLocalDate());
        }
        return out;
    }

    private static @Nullable Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp ts = rs.getTimestamp(column);
        return ts == null ? null : ts.toInstant();
    }

    /** Chuỗi mảng PostgreSQL, ví dụ {@code {1,3}} hoặc {@code {2026-12-25}}; ép kiểu bằng {@code cast(? as …[])}. */
    private static String arrayLiteral(java.util.Collection<?> values) {
        return values.stream().map(Object::toString).sorted().collect(Collectors.joining(",", "{", "}"));
    }
}
