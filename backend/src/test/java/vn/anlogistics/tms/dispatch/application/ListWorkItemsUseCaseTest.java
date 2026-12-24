package vn.anlogistics.tms.dispatch.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.dispatch.domain.WorkItemStatus;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.fleet.FleetApi;
import vn.anlogistics.tms.shared.CompanyContext;

/** Tên và số điện thoại tài xế của việc cần xử lý chỉ có ở danh sách (Đ-66). */
class ListWorkItemsUseCaseTest {

    private final UUID company = UUID.randomUUID();
    private final UUID driver = UUID.randomUUID();
    private final CompanyContext context = mock(CompanyContext.class);
    private final WorkItemStore store = mock(WorkItemStore.class);
    private final FleetApi fleet = mock(FleetApi.class);
    private final ListWorkItemsUseCase useCase = new ListWorkItemsUseCase(context, store, fleet);

    @Test
    void SOS_namesTheDriverAndReadsEachDriverOnce() {
        when(context.requireCompanyId()).thenReturn(company);
        when(store.list(company, null, 0, 50)).thenReturn(List.of(sos(driver), sos(driver), sos(null)));
        when(fleet.findDriverContact(company, driver))
                .thenReturn(Optional.of(new FleetApi.DriverContact("Tài xế Thử", "+84900000000")));

        var items = useCase.handle(null, 0, 50).items();

        assertThat(items)
                .extracting(WorkItemViews.WorkItemView::driverName)
                .containsExactly("Tài xế Thử", "Tài xế Thử", null);
        assertThat(items.getFirst().driverPhone()).isEqualTo("+84900000000");
        verify(fleet, times(1)).findDriverContact(company, driver);
    }

    @Test
    void viewWrittenToTheAuditLogHasNoPersonalData() {
        var view = WorkItemViews.view(sos(driver));

        assertThat(view.driverName()).isNull();
        assertThat(view.driverPhone()).isNull();
    }

    private static WorkItemStore.Row sos(@Nullable UUID driverUserId) {
        return new WorkItemStore.Row(
                UUID.randomUUID(),
                "SOS",
                "CRITICAL",
                WorkItemStatus.OPEN,
                "Tài xế bấm SOS",
                null,
                null,
                null,
                null,
                Instant.EPOCH,
                null,
                null,
                "Incident",
                UUID.randomUUID(),
                driverUserId,
                0);
    }
}
