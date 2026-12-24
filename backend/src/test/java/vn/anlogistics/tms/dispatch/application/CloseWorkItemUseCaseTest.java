package vn.anlogistics.tms.dispatch.application;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import vn.anlogistics.tms.dispatch.domain.WorkItemStatus;
import vn.anlogistics.tms.dispatch.infrastructure.WorkItemStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;

class CloseWorkItemUseCaseTest {

    /** Đ-62: việc của sự kiện chưa gửi được chỉ đóng khi sự kiện đã nhập hoặc đã bỏ qua. */
    @Test
    void undeliveredEventItemIsNotClosedByHand() {
        UUID company = UUID.randomUUID();
        UUID item = UUID.randomUUID();
        var context = mock(CompanyContext.class);
        when(context.requireCompanyId()).thenReturn(company);
        when(context.currentActor()).thenReturn(Optional.of(new Actor(UUID.randomUUID(), company, Set.of())));
        var store = mock(WorkItemStore.class);
        when(store.findById(company, item))
                .thenReturn(Optional.of(new WorkItemStore.Row(
                        item,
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
                        "UndeliveredEvent",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        3)));
        var useCase =
                new CloseWorkItemUseCase(context, store, Clock.systemUTC(), mock(ApplicationEventPublisher.class));

        assertThatThrownBy(() -> useCase.handle(new CloseWorkItemUseCase.Command(item, "xong", 3)))
                .isInstanceOfSatisfying(
                        BusinessRuleViolation.class,
                        ex -> org.assertj.core.api.Assertions.assertThat(ex.code())
                                .isEqualTo(ErrorCode.INVALID_STATE_TRANSITION));
        verify(store, never()).close(any(), any(), anyLong(), any(), any(), any());
    }
}
