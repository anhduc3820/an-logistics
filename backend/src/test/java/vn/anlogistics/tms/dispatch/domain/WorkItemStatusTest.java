package vn.anlogistics.tms.dispatch.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class WorkItemStatusTest {

    @Test
    void onlyClosedItemsAreFinal() {
        assertThat(WorkItemStatus.OPEN.isActive()).isTrue();
        assertThat(WorkItemStatus.IN_PROGRESS.isActive()).isTrue();
        assertThat(WorkItemStatus.CLOSED.isActive()).isFalse();
    }
}
