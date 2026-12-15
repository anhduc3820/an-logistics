package vn.anlogistics.tms.order;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import vn.anlogistics.tms.IntegrationTestBase;
import vn.anlogistics.tms.order.domain.OrderPointType;
import vn.anlogistics.tms.order.domain.OrderType;
import vn.anlogistics.tms.order.domain.RecurrenceSchedule;
import vn.anlogistics.tms.order.domain.RecurringTemplate;
import vn.anlogistics.tms.order.domain.RecurringTemplate.TemplatePoint;
import vn.anlogistics.tms.order.domain.RecurringTemplate.TemplateWindow;
import vn.anlogistics.tms.order.domain.SourceChannel;
import vn.anlogistics.tms.order.infrastructure.RecurringOrderStore;
import vn.anlogistics.tms.order.infrastructure.RecurringOrderStore.RecurringRow;

/** ORD-06 trên PostGIS thật: ánh xạ mẫu (jsonb, mảng), khoá duy nhất theo ngày (BR-31), khoá phiên bản. */
class RecurringOrderStoreIT extends IntegrationTestBase {

    @Autowired
    RecurringOrderStore store;

    @Autowired
    org.springframework.jdbc.core.simple.JdbcClient jdbc;

    private UUID company() {
        return jdbc.sql("select id from shared.companies where code = 'ANL'")
                .query(UUID.class)
                .single();
    }

    private RecurringRow row() {
        var pickup = new TemplatePoint(
                (short) 1,
                OrderPointType.PICKUP,
                null,
                null,
                "Kho A",
                null,
                null,
                null,
                null,
                new TemplateWindow(LocalTime.of(8, 0), 0),
                new TemplateWindow(LocalTime.of(10, 0), 0));
        var delivery = new TemplatePoint(
                (short) 2, OrderPointType.DELIVERY, null, null, "Kho B", null, null, null, null, null, null);
        var template = new RecurringTemplate(
                null,
                OrderType.DELIVERY,
                "REF",
                SourceChannel.PHONE,
                null,
                null,
                null,
                "Hàng khô",
                new BigDecimal("1200.50"),
                null,
                null,
                null,
                null,
                List.of(pickup, delivery),
                List.of(new RecurringTemplate.TemplateItem(
                        (short) 1, null, "Thùng", "THUNG", new BigDecimal("10"), null, null)));
        var schedule = new RecurrenceSchedule(
                Set.of(1, 3, 5), LocalDate.of(2026, 12, 1), null, Set.of(LocalDate.of(2026, 12, 25)));
        Instant now = Instant.parse("2026-12-15T00:00:00Z");
        return new RecurringRow(
                UUID.randomUUID(),
                company(),
                "Tuyến A",
                UUID.randomUUID(),
                null,
                template,
                schedule,
                null,
                null,
                null,
                now,
                now,
                0);
    }

    @Test
    void roundTripsTemplateWeekdaysAndSkipDates() {
        var row = row();
        store.insert(row, null);
        var back = store.find(row.companyId(), row.id()).orElseThrow();
        assertThat(back.template()).isEqualTo(row.template());
        assertThat(back.schedule()).isEqualTo(row.schedule());
        assertThat(back.version()).isZero();
    }

    @Test
    void BR31_uniqueRunPerPickupDate() {
        var row = row();
        store.insert(row, null);
        Instant now = Instant.parse("2026-12-15T00:00:00Z");
        var day = LocalDate.of(2026, 12, 16);
        assertThat(store.reserveRun(row.companyId(), UUID.randomUUID(), row.id(), day, now))
                .isTrue();
        assertThat(store.reserveRun(row.companyId(), UUID.randomUUID(), row.id(), day, now))
                .isFalse();
        assertThat(store.reserveRun(row.companyId(), UUID.randomUUID(), row.id(), day.plusDays(1), now))
                .isTrue();
    }

    @Test
    void updateRejectsStaleVersionAndStateChangesBumpVersion() {
        var row = row();
        store.insert(row, null);
        Instant now = Instant.parse("2026-12-15T01:00:00Z");
        assertThat(store.update(row, 5, null, now)).isFalse();
        assertThat(store.update(row, 0, null, now)).isTrue();
        assertThat(store.changeState(row.companyId(), row.id(), 1, RecurringOrderStore.StateChange.PAUSE, null, now))
                .isTrue();
        // đã tạm dừng thì không tạm dừng lần nữa
        assertThat(store.changeState(row.companyId(), row.id(), 2, RecurringOrderStore.StateChange.PAUSE, null, now))
                .isFalse();
        assertThat(store.findActiveOverlapping(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)))
                .extracting(RecurringRow::id)
                .doesNotContain(row.id());
        assertThat(store.changeState(row.companyId(), row.id(), 2, RecurringOrderStore.StateChange.RESUME, null, now))
                .isTrue();
        assertThat(store.findActiveOverlapping(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)))
                .extracting(RecurringRow::id)
                .contains(row.id());
    }
}
