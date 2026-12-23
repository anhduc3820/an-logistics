package vn.anlogistics.tms.execution.infrastructure;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import vn.anlogistics.tms.execution.domain.UndeliveredEvent;

/** Đọc ghi {@code execution.undelivered_events} (Đ-62). Không xoá dòng. */
@Repository
public class UndeliveredEventStore {

    private static final TypeReference<Map<String, Object>> PAYLOAD = new TypeReference<>() {};

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public UndeliveredEventStore(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    /** @param resolution {@code OPEN}, {@code ENTERED} hoặc {@code DISMISSED} */
    public record Row(
            UUID id,
            @Nullable String type,
            @Nullable UUID tripId,
            @Nullable UUID stopId,
            @Nullable UUID stopTaskId,
            Map<String, Object> payload,
            @Nullable Instant deviceTime,
            String reasonCode,
            Instant receivedAt,
            String resolution,
            @Nullable String resolutionNote,
            long version) {}

    public Optional<Row> findById(UUID companyId, UUID id) {
        return jdbc.sql("""
                        select id, type, trip_id, stop_id, stop_task_id, payload::text as payload, device_time,
                               reason_code, received_at, resolution, resolution_note, version
                        from execution.undelivered_events
                        where company_id = :companyId and id = :id""")
                .param("companyId", companyId)
                .param("id", id)
                .query((rs, rowNum) -> {
                    Timestamp deviceTime = rs.getTimestamp("device_time");
                    return new Row(
                            rs.getObject("id", UUID.class),
                            rs.getString("type"),
                            rs.getObject("trip_id", UUID.class),
                            rs.getObject("stop_id", UUID.class),
                            rs.getObject("stop_task_id", UUID.class),
                            json.readValue(rs.getString("payload"), PAYLOAD),
                            deviceTime == null ? null : deviceTime.toInstant(),
                            rs.getString("reason_code"),
                            rs.getTimestamp("received_at").toInstant(),
                            rs.getString("resolution"),
                            rs.getString("resolution_note"),
                            rs.getLong("version"));
                })
                .optional();
    }

    /** @return {@code false} khi dòng đã được xử lý hoặc phiên bản đã đổi */
    public boolean resolve(
            UUID companyId,
            UUID id,
            long version,
            String resolution,
            @Nullable String note,
            UUID actorId,
            Instant now) {
        return jdbc.sql("""
                        update execution.undelivered_events
                        set resolution = :resolution, resolution_note = :note, resolved_by = :actorId,
                            resolved_at = :now, updated_by = :actorId, updated_at = :now, version = version + 1
                        where company_id = :companyId and id = :id and version = :version and resolution = 'OPEN'""")
                        .param("companyId", companyId)
                        .param("id", id)
                        .param("version", version)
                        .param("resolution", resolution)
                        .param("note", note)
                        .param("actorId", actorId)
                        .param("now", Timestamp.from(now))
                        .update()
                == 1;
    }

    /**
     * @param reportedBy người đang đăng nhập lúc bàn giao
     * @param driverUserId người đã bấm; {@code null} khi điện thoại không rõ
     */
    public record NewRow(
            UUID companyId,
            UUID reportedBy,
            @Nullable UUID driverUserId,
            UUID deviceId,
            UndeliveredEvent event,
            String payloadJson,
            Instant receivedAt) {}

    /** @return {@code false} khi sự kiện đã được bàn giao trước đó */
    public boolean insertIfAbsent(NewRow row) {
        var event = row.event();
        var deviceTime = event.deviceTime();
        return jdbc.sql("""
                        insert into execution.undelivered_events (
                            id, company_id, created_at, created_by, updated_at, updated_by, driver_user_id, reported_by,
                            device_id, type, trip_id, stop_id, stop_task_id, payload, device_time, app_version,
                            reason_code, received_at)
                        values (:id, :companyId, :now, :reportedBy, :now, :reportedBy, :driverUserId, :reportedBy,
                            :deviceId, :type, :tripId, :stopId, :stopTaskId, cast(:payload as jsonb), :deviceTime,
                            :appVersion, :reasonCode, :now)
                        on conflict (id) do nothing""")
                        .param("id", event.id())
                        .param("companyId", row.companyId())
                        .param("now", Timestamp.from(row.receivedAt()))
                        .param("reportedBy", row.reportedBy())
                        .param("driverUserId", row.driverUserId())
                        .param("deviceId", row.deviceId())
                        .param("type", event.type())
                        .param("tripId", event.tripId())
                        .param("stopId", event.stopId())
                        .param("stopTaskId", event.stopTaskId())
                        .param("payload", row.payloadJson())
                        .param("deviceTime", deviceTime == null ? null : Timestamp.from(deviceTime))
                        .param("appVersion", event.appVersion())
                        .param("reasonCode", event.reasonCode())
                        .update()
                == 1;
    }

    /**
     * Điện thoại báo lại cùng mã với nội dung khác, ví dụ ảnh vừa chụp lại: thay nội dung khi dòng còn mở. Chỉ người đã báo
     * mới thay được. Tăng {@code version} để văn phòng không bỏ qua thao tác theo nội dung cũ.
     */
    public void replaceOpenContent(NewRow row) {
        jdbc.sql("""
                        update execution.undelivered_events
                        set payload = cast(:payload as jsonb), reason_code = :reasonCode, app_version = :appVersion,
                            updated_by = :reportedBy, updated_at = :now, version = version + 1
                        where company_id = :companyId and id = :id and reported_by = :reportedBy
                          and resolution = 'OPEN' and payload <> cast(:payload as jsonb)""")
                .param("payload", row.payloadJson())
                .param("reasonCode", row.event().reasonCode())
                .param("appVersion", row.event().appVersion())
                .param("reportedBy", row.reportedBy())
                .param("now", Timestamp.from(row.receivedAt()))
                .param("companyId", row.companyId())
                .param("id", row.event().id())
                .update();
    }

    /** @return {@code false} khi không có dòng nào còn mở với mã này */
    public boolean markEntered(UUID companyId, UUID id, UUID actorId, Instant now) {
        return jdbc.sql("""
                        update execution.undelivered_events
                        set resolution = 'ENTERED', resolved_by = :actorId, resolved_at = :now, updated_by = :actorId,
                            updated_at = :now, version = version + 1
                        where company_id = :companyId and id = :id and resolution = 'OPEN'""")
                        .param("companyId", companyId)
                        .param("id", id)
                        .param("actorId", actorId)
                        .param("now", Timestamp.from(now))
                        .update()
                == 1;
    }
}
