package vn.anlogistics.tms.order.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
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
import vn.anlogistics.tms.shared.BusinessTime;

/** ORD-06 trên PostGIS thật: việc nền sinh đơn đúng một lần, bỏ mẫu tạm dừng, ghi lỗi rồi thử lại đúng dòng (BR-31, BR-32). */
class GenerateRecurringOrdersIT extends IntegrationTestBase {

    @Autowired
    GenerateRecurringOrdersJob job;

    @Autowired
    RecurringOrderStore store;

    @Autowired
    JdbcClient jdbc;

    @BeforeEach
    void releaseJobLock() {
        jdbc.sql(
                        "update shared.shedlock set lock_until = timestamp '2000-01-01' where name = 'order.recurringGenerate'")
                .update();
    }

    private UUID company() {
        return jdbc.sql("select id from shared.companies where code = 'ANL'")
                .query(UUID.class)
                .single();
    }

    private UUID customer() {
        UUID id = UUID.randomUUID();
        jdbc.sql("insert into masterdata.customers (id, company_id, code, name) values (:id, :company, :code, 'KH')")
                .param("id", id)
                .param("company", company())
                .param("code", "KH-" + id.toString().substring(0, 8))
                .update();
        return id;
    }

    private RecurringRow insertTemplate(UUID customerId, Instant pausedAt) {
        var pickup = new TemplatePoint(
                (short) 1,
                OrderPointType.PICKUP,
                null,
                null,
                "Kho Long Hậu",
                null,
                null,
                null,
                null,
                new TemplateWindow(LocalTime.of(8, 0), 0),
                new TemplateWindow(LocalTime.of(10, 0), 0));
        var delivery = new TemplatePoint(
                (short) 2, OrderPointType.DELIVERY, null, null, "Đại lý A", null, null, null, null, null, null);
        var template = new RecurringTemplate(
                null,
                OrderType.DELIVERY,
                null,
                SourceChannel.OTHER,
                null,
                null,
                null,
                "Hàng khô",
                null,
                null,
                null,
                null,
                null,
                List.of(pickup, delivery),
                List.of());
        LocalDate today = BusinessTime.today(java.time.Clock.systemUTC());
        var row = new RecurringRow(
                UUID.randomUUID(),
                company(),
                "Tuyến " + UUID.randomUUID(),
                customerId,
                null,
                template,
                new RecurrenceSchedule(Set.of(1, 2, 3, 4, 5, 6, 7), today.minusDays(1), null, Set.of()),
                pausedAt,
                null,
                null,
                Instant.now(),
                Instant.now(),
                0L);
        store.insert(row, null);
        // insert luôn tạo mẫu đang chạy; tạm dừng đi qua đúng đường của use case
        if (pausedAt != null) {
            assertThat(store.changeState(
                            row.companyId(), row.id(), 0, RecurringOrderStore.StateChange.PAUSE, null, pausedAt))
                    .isTrue();
        }
        return row;
    }

    private int runs(UUID recurringId) {
        return jdbc.sql("select count(*) from ordering.recurring_order_runs where recurring_order_id = :id")
                .param("id", recurringId)
                .query(Integer.class)
                .single();
    }

    private int linkedOrders(UUID recurringId) {
        return jdbc.sql("select count(*) from ordering.recurring_order_runs where recurring_order_id = :id"
                        + " and order_id is not null")
                .param("id", recurringId)
                .query(Integer.class)
                .single();
    }

    @Test
    void BR31_secondRunSameDayCreatesNoSecondOrder() {
        var row = insertTemplate(customer(), null);

        job.run();
        releaseJobLock();
        job.run();

        // order.recurring_lead_days = 1: hôm nay và ngày mai, mỗi ngày đúng một đơn
        assertThat(runs(row.id())).isEqualTo(2);
        assertThat(linkedOrders(row.id())).isEqualTo(2);
        assertThat(jdbc.sql("""
                                select count(*) from ordering.orders o
                                  join ordering.recurring_order_runs r on r.order_id = o.id
                                 where r.recurring_order_id = :id and o.source_channel = 'OTHER'""").param("id", row.id()).query(Integer.class).single())
                .isEqualTo(2);
    }

    @Test
    void BR32_pausedTemplateGeneratesNothing() {
        var row = insertTemplate(customer(), Instant.now());

        job.run();

        assertThat(runs(row.id())).isZero();
    }

    @Test
    void BR32_unknownCustomerRecordsErrorThenRetryUpdatesSameRow() {
        UUID missing = UUID.randomUUID();
        var row = insertTemplate(missing, null);

        job.run();

        assertThat(runs(row.id())).isEqualTo(2);
        assertThat(linkedOrders(row.id())).isZero();
        assertThat(store.findOpenErrors(row.companyId()).get(row.id())).isNotNull();

        // khách xuất hiện: lần sau thử lại đúng các dòng cũ, không thêm dòng
        jdbc.sql("insert into masterdata.customers (id, company_id, code, name) values (:id, :company, :code, 'KH')")
                .param("id", missing)
                .param("company", row.companyId())
                .param("code", "KH-" + missing.toString().substring(0, 8))
                .update();
        releaseJobLock();
        job.run();

        assertThat(runs(row.id())).isEqualTo(2);
        assertThat(linkedOrders(row.id())).isEqualTo(2);
        assertThat(store.findOpenErrors(row.companyId())).doesNotContainKey(row.id());
    }
}
