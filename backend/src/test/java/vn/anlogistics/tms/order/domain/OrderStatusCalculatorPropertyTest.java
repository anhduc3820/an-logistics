package vn.anlogistics.tms.order.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import vn.anlogistics.tms.order.domain.OrderStatusCalculator.OrderPointSnapshot;

/** Mọi tổ hợp trạng thái điểm cho đúng một trạng thái đơn, khớp bảng tab 2 (xét từ trên xuống). */
class OrderStatusCalculatorPropertyTest {

    @Provide
    Arbitrary<List<OrderPointSnapshot>> orders() {
        Arbitrary<OrderPointStatus> status = Arbitraries.of(OrderPointStatus.class);
        Arbitrary<Integer> deliveries = Arbitraries.integers().between(1, 3);
        Arbitrary<Integer> pickups = Arbitraries.integers().between(1, 2);
        return Arbitraries.integers()
                .between(0, Integer.MAX_VALUE)
                .flatMap(seed -> pickups.flatMap(pc ->
                        deliveries.flatMap(dc -> status.list().ofSize(pc + dc).map(statuses -> {
                            List<OrderPointSnapshot> points = new ArrayList<>();
                            for (int i = 0; i < pc + dc; i++) {
                                var type = i < pc ? OrderPointType.PICKUP : OrderPointType.DELIVERY;
                                points.add(new OrderPointSnapshot(i + 1, type, 1, statuses.get(i), null));
                            }
                            return points;
                        }))));
    }

    /** Đ-63: chưa điểm lấy nào có hàng, có điểm lấy thất bại, còn việc giao chưa kết thúc. */
    private static boolean nothingLoaded(List<OrderPointSnapshot> live) {
        var pickups = live.stream()
                .filter(p -> p.type() == OrderPointType.PICKUP)
                .map(OrderPointSnapshot::status)
                .collect(Collectors.toSet());
        return pickups.contains(OrderPointStatus.FAILED)
                && !pickups.contains(OrderPointStatus.DONE)
                && !pickups.contains(OrderPointStatus.DONE_WITH_ISSUES)
                && live.stream()
                        .anyMatch(p -> p.type() == OrderPointType.DELIVERY
                                && !p.status().isFinished());
    }

    /** Cài đặt độc lập, đọc thẳng từ bảng tab 2. */
    private static OrderStatus expected(List<OrderPointSnapshot> all) {
        var live = all.stream()
                .filter(p -> p.status() != OrderPointStatus.CANCELLED)
                .toList();
        if (live.isEmpty()) {
            return OrderStatus.CANCELLED;
        }
        var s = live.stream().map(OrderPointSnapshot::status).collect(Collectors.toSet());
        if (s.equals(java.util.Set.of(OrderPointStatus.UNPLANNED))) {
            return OrderStatus.UNASSIGNED;
        }
        boolean started = s.contains(OrderPointStatus.IN_PROGRESS) || s.stream().anyMatch(OrderPointStatus::isFinished);
        if (!started) {
            return OrderStatus.ASSIGNED;
        }
        var pickups =
                live.stream().filter(p -> p.type() == OrderPointType.PICKUP).toList();
        var dels =
                live.stream().filter(p -> p.type() == OrderPointType.DELIVERY).toList();
        if (nothingLoaded(live) || pickups.stream().anyMatch(p -> !p.status().isFinished())) {
            return OrderStatus.PICKING_UP;
        }
        if (dels.stream().anyMatch(p -> !p.status().isFinished())) {
            return dels.stream()
                            .anyMatch(p -> p.status() == OrderPointStatus.DONE
                                    || p.status() == OrderPointStatus.DONE_WITH_ISSUES)
                    ? OrderStatus.PARTIALLY_DONE
                    : OrderStatus.IN_TRANSIT;
        }
        if (!dels.isEmpty() && dels.stream().allMatch(p -> p.status() == OrderPointStatus.FAILED)) {
            return OrderStatus.FAILED;
        }
        return live.stream()
                        .anyMatch(p -> p.status() == OrderPointStatus.DONE_WITH_ISSUES
                                || p.status() == OrderPointStatus.FAILED)
                ? OrderStatus.DONE_WITH_ISSUES
                : OrderStatus.DONE;
    }

    @Property(tries = 1000)
    void everyCombinationYieldsExactlyOneStatusMatchingTheTable(@ForAll("orders") List<OrderPointSnapshot> points) {
        var result = OrderStatusCalculator.compute(false, points);

        assertThat(result).isEqualTo(expected(points));
        // Chưa bị huỷ thì không bao giờ ra CANCELLED trừ khi mọi điểm đã huỷ; không bao giờ ra RESCHEDULED (attempt 1)
        assertThat(result).isNotEqualTo(OrderStatus.RESCHEDULED);
    }

    @Property(tries = 500)
    void unplannedRetryDeliveryIsRescheduled(@ForAll("orders") List<OrderPointSnapshot> points) {
        var retried = new ArrayList<>(points);
        var last = points.getLast();
        retried.add(new OrderPointSnapshot(last.seq(), OrderPointType.DELIVERY, 2, OrderPointStatus.UNPLANNED, null));

        var live = OrderStatusCalculator.effectivePoints(retried);
        assertThat(OrderStatusCalculator.compute(false, retried))
                .isEqualTo(nothingLoaded(live) ? OrderStatus.PICKING_UP : OrderStatus.RESCHEDULED);
    }

    @Property(tries = 500)
    void parentStatusFollowsTheSplitRule(@ForAll List<OrderStatus> children) {
        var live = children.stream().filter(s -> s != OrderStatus.CANCELLED).toList();
        var notStarted = java.util.Set.of(OrderStatus.UNASSIGNED, OrderStatus.RESCHEDULED, OrderStatus.ASSIGNED);

        var result = OrderStatusCalculator.computeParentStatus(children);

        if (live.isEmpty() || notStarted.containsAll(live)) {
            assertThat(result).isEmpty();
        } else if (live.stream().allMatch(s -> s == OrderStatus.DONE)) {
            assertThat(result).contains(OrderStatus.DONE);
        } else if (live.contains(OrderStatus.FAILED) || live.contains(OrderStatus.DONE_WITH_ISSUES)) {
            assertThat(result).contains(OrderStatus.DONE_WITH_ISSUES);
        } else {
            assertThat(result).contains(OrderStatus.PARTIALLY_DONE);
        }
    }

    @Property(tries = 200)
    void cancelledOrderIsAlwaysCancelled(@ForAll("orders") List<OrderPointSnapshot> points) {
        assertThat(OrderStatusCalculator.compute(true, points)).isEqualTo(OrderStatus.CANCELLED);
    }
}
