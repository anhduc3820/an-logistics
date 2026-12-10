package vn.anlogistics.tms.settlement.infrastructure;

import java.sql.Array;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import vn.anlogistics.tms.settlement.domain.SettlementPeriodStatus;
import vn.anlogistics.tms.settlement.domain.StatementLineData;
import vn.anlogistics.tms.shared.PageResult;
import vn.anlogistics.tms.shared.events.dispatch.StopTaskCompleted;
import vn.anlogistics.tms.shared.events.dispatch.TripCompleted;
import vn.anlogistics.tms.shared.events.execution.BillableFactsRecorded;
import vn.anlogistics.tms.shared.events.order.OrderCompleted;

/** Lưu trữ kỳ đối soát, dòng bảng kê và bảng chiếu sự kiện của {@code settlement} (tab 3 § Đối soát, Đ-05, Đ-43). */
@Repository
public class StatementStore {

    private static final TypeReference<List<StopTaskCompleted>> STOP_TASK_LIST = new TypeReference<>() {};
    private static final TypeReference<List<BillableFactsRecorded.Fact>> FACT_LIST = new TypeReference<>() {};

    public record PeriodRow(
            UUID id,
            UUID companyId,
            UUID customerId,
            @Nullable UUID contractId,
            LocalDate periodStart,
            LocalDate periodEnd,
            SettlementPeriodStatus status,
            int currentVersion,
            @Nullable LocalDate customerConfirmedOn,
            @Nullable String customerConfirmedBy,
            @Nullable String customerConfirmationNote,
            int lineCount,
            long version) {}

    public record LineRow(
            UUID id,
            UUID companyId,
            @Nullable UUID periodId,
            UUID customerId,
            @Nullable UUID contractId,
            UUID orderId,
            @Nullable UUID tripId,
            StatementLineData data,
            List<String> flags,
            Instant updatedAt,
            long version) {}

    public record TripSnapshotRow(
            UUID tripId,
            UUID companyId,
            @Nullable TripCompleted trip,
            int factsRevision,
            List<BillableFactsRecorded.Fact> facts,
            boolean edited) {}

    public record OrderSnapshotRow(
            UUID orderId,
            UUID companyId,
            @Nullable OrderCompleted order,
            @Nullable String cancelReasonCode,
            @Nullable Boolean lateCancel,
            List<StopTaskCompleted> stopTasks,
            @Nullable String paperworkStatus,
            @Nullable Instant paperworkReceivedAt,
            List<UUID> tripIds) {}

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public StatementStore(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    /**
     * Xếp hàng mọi thao tác ghi bảng chiếu, dòng và kỳ của một công ty đến hết giao dịch: các listener đọc rồi ghi đè
     * JSON, và không được chèn dòng vào kỳ đang chốt (ADR-13, BR-24).
     */
    public void lockCompany(UUID companyId) {
        jdbc.sql("select pg_advisory_xact_lock(hashtextextended(:key, 0))")
                .param("key", "settlement:" + companyId)
                .query((rs, rowNum) -> Boolean.TRUE)
                .single();
    }

    public Optional<PeriodRow> findPeriod(
            UUID companyId, UUID customerId, @Nullable UUID contractId, LocalDate periodStart) {
        var sql = contractId == null ? """
                        select p.*, (select count(*) from settlement.statement_lines l where l.period_id = p.id) as line_count
                        from settlement.settlement_periods p
                        where p.company_id = :companyId and p.customer_id = :customerId
                          and p.contract_id is null and p.period_start = :periodStart""" : """
                        select p.*, (select count(*) from settlement.statement_lines l where l.period_id = p.id) as line_count
                        from settlement.settlement_periods p
                        where p.company_id = :companyId and p.customer_id = :customerId
                          and p.contract_id = :contractId and p.period_start = :periodStart""";
        var spec = jdbc.sql(sql)
                .param("companyId", companyId)
                .param("customerId", customerId)
                .param("periodStart", Date.valueOf(periodStart));
        if (contractId != null) {
            spec = spec.param("contractId", contractId);
        }
        return spec.query(StatementStore::mapPeriod).optional();
    }

    public Optional<PeriodRow> findPeriodById(UUID companyId, UUID periodId) {
        return jdbc.sql("""
                        select p.*, (select count(*) from settlement.statement_lines l where l.period_id = p.id) as line_count
                        from settlement.settlement_periods p
                        where p.company_id = :companyId and p.id = :id""")
                .param("companyId", companyId)
                .param("id", periodId)
                .query(StatementStore::mapPeriod)
                .optional();
    }

    public Optional<PeriodRow> findPeriodByIdForUpdate(UUID companyId, UUID periodId) {
        return jdbc.sql("""
                        select p.*, (select count(*) from settlement.statement_lines l where l.period_id = p.id) as line_count
                        from settlement.settlement_periods p
                        where p.company_id = :companyId and p.id = :id
                        for update""")
                .param("companyId", companyId)
                .param("id", periodId)
                .query(StatementStore::mapPeriod)
                .optional();
    }

    public void saveCustomerConfirmation(
            UUID companyId,
            UUID periodId,
            LocalDate confirmedOn,
            @Nullable String confirmedBy,
            @Nullable String note,
            Instant now,
            UUID actorId) {
        jdbc.sql("""
                        update settlement.settlement_periods
                        set customer_confirmed_on = :confirmedOn, customer_confirmed_by = :confirmedBy,
                            customer_confirmation_note = :note, updated_at = :now, updated_by = :actorId,
                            version = version + 1
                        where company_id = :companyId and id = :periodId""")
                .param("confirmedOn", Date.valueOf(confirmedOn))
                .param("confirmedBy", confirmedBy)
                .param("note", note)
                .param("now", Timestamp.from(now))
                .param("actorId", actorId)
                .param("companyId", companyId)
                .param("periodId", periodId)
                .update();
    }

    public PeriodRow getOrCreatePeriod(
            UUID companyId,
            UUID newId,
            UUID customerId,
            @Nullable UUID contractId,
            LocalDate periodStart,
            LocalDate periodEnd,
            Instant now) {
        jdbc.sql("""
                        insert into settlement.settlement_periods
                          (id, company_id, created_at, updated_at, version, customer_id, contract_id,
                           period_start, period_end, status, current_version)
                        values (:id, :companyId, :now, :now, 0, :customerId, :contractId,
                                :periodStart, :periodEnd, 'OPEN', 0)
                        on conflict (company_id, customer_id, contract_id, period_start) do nothing""")
                .param("id", newId)
                .param("companyId", companyId)
                .param("now", Timestamp.from(now))
                .param("customerId", customerId)
                .param("contractId", contractId)
                .param("periodStart", Date.valueOf(periodStart))
                .param("periodEnd", Date.valueOf(periodEnd))
                .update();
        return findPeriod(companyId, customerId, contractId, periodStart).orElseThrow();
    }

    public PageResult<PeriodRow> listPeriods(
            UUID companyId, @Nullable UUID customerId, @Nullable SettlementPeriodStatus status, int page, int size) {
        var where = new StringBuilder(" where p.company_id = :companyId");
        if (customerId != null) {
            where.append(" and p.customer_id = :customerId");
        }
        if (status != null) {
            where.append(" and p.status = :status");
        }
        var countSpec = jdbc.sql("select count(*) from settlement.settlement_periods p" + where)
                .param("companyId", companyId);
        if (customerId != null) {
            countSpec = countSpec.param("customerId", customerId);
        }
        if (status != null) {
            countSpec = countSpec.param("status", status.name());
        }
        long total = countSpec.query(Long.class).single();

        var listSpec = jdbc.sql("""
                        select p.*, (select count(*) from settlement.statement_lines l where l.period_id = p.id) as line_count
                        from settlement.settlement_periods p"""
                        + where
                        + " order by p.period_start desc, p.created_at desc, p.id desc limit :limit offset :offset")
                .param("companyId", companyId)
                .param("limit", size)
                .param("offset", (long) page * size);
        if (customerId != null) {
            listSpec = listSpec.param("customerId", customerId);
        }
        if (status != null) {
            listSpec = listSpec.param("status", status.name());
        }
        return new PageResult<>(listSpec.query(StatementStore::mapPeriod).list(), page, size, total);
    }

    public Optional<LineRow> findLineByOrder(UUID companyId, UUID orderId) {
        return jdbc.sql("""
                        select id, company_id, period_id, customer_id, contract_id, order_id, trip_id,
                               data::text as data_json, flags, updated_at, version
                        from settlement.statement_lines
                        where company_id = :companyId and order_id = :orderId""")
                .param("companyId", companyId)
                .param("orderId", orderId)
                .query(this::mapLine)
                .optional();
    }

    public List<LineRow> listLinesByPeriod(UUID companyId, UUID periodId) {
        return jdbc.sql("""
                        select id, company_id, period_id, customer_id, contract_id, order_id, trip_id,
                               data::text as data_json, flags, updated_at, version
                        from settlement.statement_lines
                        where company_id = :companyId and period_id = :periodId
                        order by data->>'completedAt' asc nulls last, data->>'orderCode' asc, id asc""")
                .param("companyId", companyId)
                .param("periodId", periodId)
                .query(this::mapLine)
                .list();
    }

    public List<LineRow> listAwaitingPaperworkLines(UUID companyId, @Nullable UUID customerId) {
        var sql = new StringBuilder("""
                select id, company_id, period_id, customer_id, contract_id, order_id, trip_id,
                       data::text as data_json, flags, updated_at, version
                from settlement.statement_lines
                where company_id = :companyId and period_id is null""");
        if (customerId != null) {
            sql.append(" and customer_id = :customerId");
        }
        sql.append(" order by data->>'completedAt' asc nulls last, data->>'orderCode' asc, id asc");
        var spec = jdbc.sql(sql.toString()).param("companyId", companyId);
        if (customerId != null) {
            spec = spec.param("customerId", customerId);
        }
        return spec.query(this::mapLine).list();
    }

    public void upsertLine(
            UUID id,
            UUID companyId,
            @Nullable UUID periodId,
            UUID customerId,
            @Nullable UUID contractId,
            UUID orderId,
            @Nullable UUID tripId,
            StatementLineData data,
            List<String> flags,
            Instant now) {
        jdbc.sql("""
                        insert into settlement.statement_lines
                          (id, company_id, created_at, updated_at, version, period_id, customer_id, contract_id,
                           order_id, trip_id, data, flags)
                        values (:id, :companyId, :now, :now, 0, :periodId, :customerId, :contractId,
                                :orderId, :tripId, cast(:data as jsonb), :flags)
                        on conflict (company_id, order_id) do update set
                          period_id = excluded.period_id,
                          customer_id = excluded.customer_id,
                          contract_id = excluded.contract_id,
                          trip_id = excluded.trip_id,
                          data = excluded.data,
                          flags = excluded.flags,
                          updated_at = excluded.updated_at,
                          version = settlement.statement_lines.version + 1""")
                .param("id", id)
                .param("companyId", companyId)
                .param("now", Timestamp.from(now))
                .param("periodId", periodId)
                .param("customerId", customerId)
                .param("contractId", contractId)
                .param("orderId", orderId)
                .param("tripId", tripId)
                .param("data", json.writeValueAsString(data))
                .param("flags", flags.toArray(String[]::new))
                .update();
    }

    public Optional<OrderSnapshotRow> findOrderSnapshot(UUID companyId, UUID orderId) {
        return jdbc.sql("""
                        select order_id, company_id, order_data::text as order_json, cancel_reason_code, late_cancel,
                               stop_tasks::text as tasks_json, paperwork_status, paperwork_received_at, trip_ids
                        from settlement.order_snapshots
                        where company_id = :companyId and order_id = :orderId""")
                .param("companyId", companyId)
                .param("orderId", orderId)
                .query(this::mapOrderSnapshot)
                .optional();
    }

    public void saveOrderCompleted(OrderCompleted event, Instant now) {
        jdbc.sql("""
                        insert into settlement.order_snapshots (order_id, company_id, order_data, updated_at)
                        values (:orderId, :companyId, cast(:orderData as jsonb), :now)
                        on conflict (order_id) do update set
                          order_data = excluded.order_data,
                          updated_at = excluded.updated_at""")
                .param("orderId", event.orderId())
                .param("companyId", event.companyId())
                .param("orderData", json.writeValueAsString(event))
                .param("now", Timestamp.from(now))
                .update();
    }

    public void saveOrderCancelled(UUID companyId, UUID orderId, String reasonCode, boolean lateCancel, Instant now) {
        jdbc.sql("""
                        insert into settlement.order_snapshots
                          (order_id, company_id, cancel_reason_code, late_cancel, updated_at)
                        values (:orderId, :companyId, :reasonCode, :lateCancel, :now)
                        on conflict (order_id) do update set
                          cancel_reason_code = excluded.cancel_reason_code,
                          late_cancel = excluded.late_cancel,
                          updated_at = excluded.updated_at""")
                .param("orderId", orderId)
                .param("companyId", companyId)
                .param("reasonCode", reasonCode)
                .param("lateCancel", lateCancel)
                .param("now", Timestamp.from(now))
                .update();
    }

    public void addStopTaskCompleted(StopTaskCompleted event, Instant now) {
        var existing = findOrderSnapshot(event.companyId(), event.orderId());
        var tasks = new ArrayList<StopTaskCompleted>();
        var tripIds = new LinkedHashSet<UUID>();
        if (existing.isPresent()) {
            existing.get().stopTasks().stream()
                    .filter(t -> !t.stopTaskId().equals(event.stopTaskId()))
                    .forEach(tasks::add);
            tripIds.addAll(existing.get().tripIds());
        }
        tasks.add(event);
        tripIds.add(event.tripId());
        jdbc.sql("""
                        insert into settlement.order_snapshots
                          (order_id, company_id, stop_tasks, trip_ids, updated_at)
                        values (:orderId, :companyId, cast(:tasks as jsonb), :tripIds, :now)
                        on conflict (order_id) do update set
                          stop_tasks = excluded.stop_tasks,
                          trip_ids = excluded.trip_ids,
                          updated_at = excluded.updated_at""")
                .param("orderId", event.orderId())
                .param("companyId", event.companyId())
                .param("tasks", json.writeValueAsString(tasks))
                .param("tripIds", tripIds.toArray(UUID[]::new))
                .param("now", Timestamp.from(now))
                .update();
    }

    public void linkOrderToTrip(UUID companyId, UUID orderId, UUID tripId, Instant now) {
        var existing = findOrderSnapshot(companyId, orderId);
        var tripIds = new LinkedHashSet<UUID>();
        existing.ifPresent(row -> tripIds.addAll(row.tripIds()));
        if (!tripIds.add(tripId) && existing.isPresent()) {
            return;
        }
        jdbc.sql("""
                        insert into settlement.order_snapshots (order_id, company_id, trip_ids, updated_at)
                        values (:orderId, :companyId, :tripIds, :now)
                        on conflict (order_id) do update set
                          trip_ids = excluded.trip_ids,
                          updated_at = excluded.updated_at""")
                .param("orderId", orderId)
                .param("companyId", companyId)
                .param("tripIds", tripIds.toArray(UUID[]::new))
                .param("now", Timestamp.from(now))
                .update();
    }

    public void savePaperworkStatus(UUID companyId, UUID orderId, String status, Instant occurredAt, Instant now) {
        Instant receivedAt = "RECEIVED_BY_OFFICE".equals(status) ? occurredAt : null;
        jdbc.sql("""
                        insert into settlement.order_snapshots
                          (order_id, company_id, paperwork_status, paperwork_received_at, updated_at)
                        values (:orderId, :companyId, :status, :receivedAt, :now)
                        on conflict (order_id) do update set
                          paperwork_status = excluded.paperwork_status,
                          paperwork_received_at = coalesce(
                            settlement.order_snapshots.paperwork_received_at, excluded.paperwork_received_at),
                          updated_at = excluded.updated_at""")
                .param("orderId", orderId)
                .param("companyId", companyId)
                .param("status", status)
                .param("receivedAt", receivedAt == null ? null : Timestamp.from(receivedAt))
                .param("now", Timestamp.from(now))
                .update();
    }

    public List<UUID> findOrderIdsByTrip(UUID companyId, UUID tripId) {
        return jdbc.sql("""
                        select order_id from settlement.order_snapshots
                        where company_id = :companyId and :tripId = any(trip_ids)""")
                .param("companyId", companyId)
                .param("tripId", tripId)
                .query(UUID.class)
                .list();
    }

    public List<TripSnapshotRow> findTripSnapshots(UUID companyId, List<UUID> tripIds) {
        if (tripIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("""
                        select trip_id, company_id, trip_data::text as trip_json, facts_revision,
                               facts_data::text as facts_json, edited
                        from settlement.trip_snapshots
                        where company_id = :companyId and trip_id in (:tripIds)""")
                .param("companyId", companyId)
                .param("tripIds", tripIds)
                .query(this::mapTripSnapshot)
                .list();
    }

    public void saveTripCompleted(TripCompleted event, Instant now) {
        jdbc.sql("""
                        insert into settlement.trip_snapshots (trip_id, company_id, trip_data, updated_at)
                        values (:tripId, :companyId, cast(:tripData as jsonb), :now)
                        on conflict (trip_id) do update set
                          trip_data = excluded.trip_data,
                          updated_at = excluded.updated_at""")
                .param("tripId", event.tripId())
                .param("companyId", event.companyId())
                .param("tripData", json.writeValueAsString(event))
                .param("now", Timestamp.from(now))
                .update();
    }

    /** Trả {@code true} khi bản mới hơn được ghi; {@code false} khi {@code revision <= facts_revision} (Đ-08). */
    public boolean saveBillableFactsIfNewer(BillableFactsRecorded event, Instant now) {
        int updated = jdbc.sql("""
                        insert into settlement.trip_snapshots
                          (trip_id, company_id, facts_revision, facts_data, updated_at)
                        values (:tripId, :companyId, :revision, cast(:facts as jsonb), :now)
                        on conflict (trip_id) do update set
                          facts_revision = excluded.facts_revision,
                          facts_data = excluded.facts_data,
                          updated_at = excluded.updated_at
                        where settlement.trip_snapshots.facts_revision < excluded.facts_revision""")
                .param("tripId", event.tripId())
                .param("companyId", event.companyId())
                .param("revision", event.revision())
                .param("facts", json.writeValueAsString(event.facts()))
                .param("now", Timestamp.from(now))
                .update();
        return updated > 0;
    }

    public void markTripEdited(UUID companyId, UUID tripId, Instant now) {
        jdbc.sql("""
                        insert into settlement.trip_snapshots (trip_id, company_id, edited, updated_at)
                        values (:tripId, :companyId, true, :now)
                        on conflict (trip_id) do update set
                          edited = true,
                          updated_at = excluded.updated_at""")
                .param("tripId", tripId)
                .param("companyId", companyId)
                .param("now", Timestamp.from(now))
                .update();
    }

    /** Cập nhật mốc giờ điểm dừng trong {@code order_snapshots} khi điều phối sửa số liệu sau hoàn thành (BR-22). */
    public void applyStopTimestampCorrection(
            UUID companyId, UUID orderId, UUID stopId, String field, @Nullable Instant value, Instant now) {
        String raw = jdbc.sql("""
                        select stop_tasks::text from settlement.order_snapshots
                        where company_id = :companyId and order_id = :orderId""")
                .param("companyId", companyId)
                .param("orderId", orderId)
                .query(String.class)
                .optional()
                .orElse(null);
        if (raw == null) {
            return;
        }
        var array = (tools.jackson.databind.node.ArrayNode) json.readTree(raw);
        String jsonField = switch (field) {
            case "ARRIVED_AT" -> "arrivedAt";
            case "WORK_STARTED_AT" -> "workStartedAt";
            case "DONE_AT" -> "completedAt";
            case "DEPARTED_AT" -> "departedAt";
            default -> null;
        };
        if (jsonField == null) {
            return;
        }
        String stopIdStr = stopId.toString();
        for (var elem : array) {
            if (elem instanceof tools.jackson.databind.node.ObjectNode obj
                    && stopIdStr.equals(obj.path("stopId").asText())) {
                if (value == null && !"completedAt".equals(jsonField)) {
                    obj.putNull(jsonField);
                } else if (value != null) {
                    obj.put(jsonField, value.toString());
                }
            }
        }
        jdbc.sql("""
                        update settlement.order_snapshots
                        set stop_tasks = cast(:tasks as jsonb), updated_at = :now
                        where company_id = :companyId and order_id = :orderId""")
                .param("tasks", json.writeValueAsString(array))
                .param("now", Timestamp.from(now))
                .param("companyId", companyId)
                .param("orderId", orderId)
                .update();
    }

    private static PeriodRow mapPeriod(ResultSet rs, int rowNum) throws SQLException {
        Date confirmed = rs.getDate("customer_confirmed_on");
        return new PeriodRow(
                rs.getObject("id", UUID.class),
                rs.getObject("company_id", UUID.class),
                rs.getObject("customer_id", UUID.class),
                rs.getObject("contract_id", UUID.class),
                rs.getDate("period_start").toLocalDate(),
                rs.getDate("period_end").toLocalDate(),
                SettlementPeriodStatus.valueOf(rs.getString("status")),
                rs.getInt("current_version"),
                confirmed == null ? null : confirmed.toLocalDate(),
                rs.getString("customer_confirmed_by"),
                rs.getString("customer_confirmation_note"),
                rs.getInt("line_count"),
                rs.getLong("version"));
    }

    private LineRow mapLine(ResultSet rs, int rowNum) throws SQLException {
        return new LineRow(
                rs.getObject("id", UUID.class),
                rs.getObject("company_id", UUID.class),
                rs.getObject("period_id", UUID.class),
                rs.getObject("customer_id", UUID.class),
                rs.getObject("contract_id", UUID.class),
                rs.getObject("order_id", UUID.class),
                rs.getObject("trip_id", UUID.class),
                json.readValue(rs.getString("data_json"), StatementLineData.class),
                readStringArray(rs, "flags"),
                rs.getTimestamp("updated_at").toInstant(),
                rs.getLong("version"));
    }

    private TripSnapshotRow mapTripSnapshot(ResultSet rs, int rowNum) throws SQLException {
        String tripJson = rs.getString("trip_json");
        String factsJson = rs.getString("facts_json");
        return new TripSnapshotRow(
                rs.getObject("trip_id", UUID.class),
                rs.getObject("company_id", UUID.class),
                tripJson == null ? null : json.readValue(tripJson, TripCompleted.class),
                rs.getInt("facts_revision"),
                factsJson == null ? List.of() : json.readValue(factsJson, FACT_LIST),
                rs.getBoolean("edited"));
    }

    private OrderSnapshotRow mapOrderSnapshot(ResultSet rs, int rowNum) throws SQLException {
        String orderJson = rs.getString("order_json");
        String tasksJson = rs.getString("tasks_json");
        Boolean lateCancel = rs.getObject("late_cancel", Boolean.class);
        Timestamp receivedTs = rs.getTimestamp("paperwork_received_at");
        return new OrderSnapshotRow(
                rs.getObject("order_id", UUID.class),
                rs.getObject("company_id", UUID.class),
                orderJson == null ? null : json.readValue(orderJson, OrderCompleted.class),
                rs.getString("cancel_reason_code"),
                lateCancel,
                tasksJson == null ? List.of() : json.readValue(tasksJson, STOP_TASK_LIST),
                rs.getString("paperwork_status"),
                receivedTs == null ? null : receivedTs.toInstant(),
                readUuidArray(rs, "trip_ids"));
    }

    private static List<String> readStringArray(ResultSet rs, String col) throws SQLException {
        Array arr = rs.getArray(col);
        if (arr == null) {
            return List.of();
        }
        try {
            return List.copyOf(Arrays.asList((String[]) arr.getArray()));
        } finally {
            arr.free();
        }
    }

    private static List<UUID> readUuidArray(ResultSet rs, String col) throws SQLException {
        Array arr = rs.getArray(col);
        if (arr == null) {
            return List.of();
        }
        try {
            return List.copyOf(Arrays.asList((UUID[]) arr.getArray()));
        } finally {
            arr.free();
        }
    }
}
