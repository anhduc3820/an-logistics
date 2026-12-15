package vn.anlogistics.tms.notification.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.notification.domain.TrackedOrder;
import vn.anlogistics.tms.notification.domain.TrackedOrder.Photo;
import vn.anlogistics.tms.notification.domain.TrackedOrder.Plan;
import vn.anlogistics.tms.notification.domain.TrackedOrder.PlanStop;
import vn.anlogistics.tms.notification.domain.TrackedOrder.Point;
import vn.anlogistics.tms.notification.infrastructure.TrackedOrderStore;
import vn.anlogistics.tms.notification.infrastructure.TrackingLinkStore;
import vn.anlogistics.tms.notification.infrastructure.TrackingLinkStore.LinkRow;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;
import vn.anlogistics.tms.shared.FileStorage;
import vn.anlogistics.tms.tracking.TrackingApi;
import vn.anlogistics.tms.tracking.TrackingApi.VehiclePosition;

/** Trang theo dõi đơn công khai: chỉ dữ liệu của đơn này, mã sai/hết hạn đều 404 (TRK-04, Đ-47). */
class TrackingPageTest {

    private static final Instant NOW = Instant.parse("2026-12-15T03:00:00Z");
    private static final String CODE = "A".repeat(22);

    private final TrackingRateLimiter limiter = mock(TrackingRateLimiter.class);
    private final TrackingLinkStore links = mock(TrackingLinkStore.class);
    private final TrackedOrderStore orders = mock(TrackedOrderStore.class);
    private final TrackingApi tracking = mock(TrackingApi.class);
    private final FileStorage storage = mock(FileStorage.class);
    private final TrackingLinkResolver resolver =
            new TrackingLinkResolver(limiter, links, orders, Clock.fixed(NOW, ZoneOffset.UTC));
    private final GetTrackingPageUseCase page =
            new GetTrackingPageUseCase(resolver, tracking, new TrackingPageRenderer());

    private final UUID company = UUID.randomUUID();
    private final UUID orderId = UUID.randomUUID();
    private final UUID vehicle = UUID.randomUUID();
    private final UUID pickup = UUID.randomUUID();
    private final UUID delivery = UUID.randomUUID();

    private TrackedOrder order() {
        return TrackedOrder.create(
                orderId,
                company,
                UUID.randomUUID(),
                "DH-001",
                "STANDARD",
                List.of(
                        Point.planned(pickup, "PICKUP", 1, "Kho <b>A</b>", null, null),
                        Point.planned(delivery, "DELIVERY", 2, "Kho B", null, null)));
    }

    private void linkExists(TrackedOrder order) {
        when(links.findActiveByCode(CODE, NOW))
                .thenReturn(Optional.of(new LinkRow(UUID.randomUUID(), company, orderId, CODE, null, null, 0L)));
        when(orders.find(company, orderId)).thenReturn(Optional.of(order));
    }

    private static TrackedOrder onTrip(TrackedOrder o, UUID vehicle, UUID... ordersAtFirstStop) {
        return o.withPlan(new Plan(
                UUID.randomUUID(),
                "IN_PROGRESS",
                vehicle,
                List.of(new PlanStop(UUID.randomUUID(), 1, List.of(ordersAtFirstStop), false)),
                NOW));
    }

    @Test
    void TRK04_unknownCodeIs404() {
        when(links.findActiveByCode(CODE, NOW)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> page.handle(CODE, "1.1.1.1"))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(e -> ((BusinessRuleViolation) e).code())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    void TRK04_malformedCodeIs404WithoutTouchingTheDatabase() {
        assertThatThrownBy(() -> page.handle("x", "1.1.1.1"))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(e -> ((BusinessRuleViolation) e).code())
                .isEqualTo(ErrorCode.NOT_FOUND);

        verify(links, never()).findActiveByCode(any(), any());
    }

    @Test
    void TRK04_ipIsRateLimitedBeforeAnyLookup() {
        org.mockito.Mockito.doThrow(new BusinessRuleViolation(ErrorCode.RATE_LIMITED, List.of()))
                .when(limiter)
                .checkIp("9.9.9.9");

        assertThatThrownBy(() -> page.handle(CODE, "9.9.9.9"))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(e -> ((BusinessRuleViolation) e).code())
                .isEqualTo(ErrorCode.RATE_LIMITED);
        verify(links, never()).findActiveByCode(any(), any());
    }

    @Test
    void TRK04_codeIsRateLimitedOnlyAfterItExists() {
        when(links.findActiveByCode(CODE, NOW)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> page.handle(CODE, "1.1.1.1")).isInstanceOf(BusinessRuleViolation.class);

        verify(limiter, never()).checkCode(any());
    }

    @Test
    void TRK04_pageShowsOnlyThisOrdersPointsAndEscapesText() {
        linkExists(order());

        String html = page.handle(CODE, "1.1.1.1");

        assertThat(html).contains("DH-001").contains("Giao hàng · điểm 2");
        assertThat(html).contains("Kho &lt;b&gt;A&lt;/b&gt;").doesNotContain("<b>A</b>");
        verify(limiter).checkCode(CODE);
    }

    @Test
    void TRK04_hidesPositionWhenNextStopIsNotOwn() {
        var other = UUID.randomUUID();
        linkExists(onTrip(order(), vehicle, other));

        String html = page.handle(CODE, "1.1.1.1");

        assertThat(html).doesNotContain("Xe đang trên đường");
        verify(tracking, never()).latestPosition(any(), any());
    }

    @Test
    void TRK04_showsPositionWhenNextStopIsOwnAndTripInProgress() {
        linkExists(onTrip(order(), vehicle, orderId));
        when(tracking.latestPosition(company, vehicle)).thenReturn(Optional.of(new VehiclePosition(10.5, 106.7, NOW)));

        String html = page.handle(CODE, "1.1.1.1");

        assertThat(html).contains("Xe đang trên đường tới điểm của đơn này");
        assertThat(html).contains("google.com/maps?q=10.5,106.7");
        assertThat(html).contains("15/12/2026 10:00");
    }

    @Test
    void TRK04_photosOnlyListedForPointsOfThisOrderWithStableIndex() {
        var photo = new Photo(UUID.randomUUID(), "proofs/secret-key.jpg");
        linkExists(order().withPointCompleted(delivery, "DONE", NOW, NOW, List.of(photo)));

        String html = page.handle(CODE, "1.1.1.1");

        assertThat(html).contains("/t/" + CODE + "/photos/1");
        assertThat(html).doesNotContain("secret-key");
    }

    @Test
    void TRK04_photoIndexOutOfRangeIs404AndInRangeIsPresigned() {
        var photo = new Photo(UUID.randomUUID(), "proofs/a.jpg");
        linkExists(order().withPointCompleted(delivery, "DONE", NOW, NOW, List.of(photo)));
        when(storage.presignDownload(any(), any(), any()))
                .thenReturn(new FileStorage.PresignedDownload("proofs/a.jpg", "https://s3.example/a?sig=1", NOW));
        var useCase = new ResolveTrackingPhotoUseCase(resolver, storage);

        assertThat(useCase.handle(CODE, 1, "1.1.1.1")).isEqualTo("https://s3.example/a?sig=1");
        for (int bad : new int[] {0, 2, -1}) {
            assertThatThrownBy(() -> useCase.handle(CODE, bad, "1.1.1.1"))
                    .isInstanceOf(BusinessRuleViolation.class)
                    .extracting(e -> ((BusinessRuleViolation) e).code())
                    .isEqualTo(ErrorCode.NOT_FOUND);
        }
    }
}
