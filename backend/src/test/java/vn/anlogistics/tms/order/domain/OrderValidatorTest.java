package vn.anlogistics.tms.order.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.order.domain.OrderValidator.ItemDraft;
import vn.anlogistics.tms.order.domain.OrderValidator.PointDraft;
import vn.anlogistics.tms.shared.FieldViolation;

class OrderValidatorTest {

    private static final UUID CUSTOMER = UUID.randomUUID();
    private static final UUID OTHER_CUSTOMER = UUID.randomUUID();
    private static final UUID PARTY = UUID.randomUUID();
    private static final UUID LOCATION = UUID.randomUUID();
    private static final UUID CONTRACT = UUID.randomUUID();
    private static final Instant T0 = Instant.parse("2026-12-06T01:00:00Z");

    /** Khách CUSTOMER có PARTY, CONTRACT; chỉ LOCATION tồn tại. */
    private final OrderValidator.ReferenceChecker refs = new OrderValidator.ReferenceChecker() {
        @Override
        public boolean customerExists(UUID customerId) {
            return Set.of(CUSTOMER, OTHER_CUSTOMER).contains(customerId);
        }

        @Override
        public boolean partyBelongsToCustomer(UUID partyId, UUID customerId) {
            return PARTY.equals(partyId) && CUSTOMER.equals(customerId);
        }

        @Override
        public boolean contractBelongsToCustomer(UUID contractId, UUID customerId) {
            return CONTRACT.equals(contractId) && CUSTOMER.equals(customerId);
        }

        @Override
        public boolean locationExists(UUID locationId) {
            return LOCATION.equals(locationId);
        }
    };

    private static PointDraft pickup(int seq) {
        return new PointDraft((short) seq, OrderPointType.PICKUP, PARTY, null, null, null, null);
    }

    private static PointDraft delivery(int seq) {
        return new PointDraft((short) seq, OrderPointType.DELIVERY, null, null, "12 Lê Lợi, Q1", null, null);
    }

    @Test
    void BUG002_acceptsCoordinatesInsideWgs84AndMissingOnes() {
        assertThat(OrderValidator.checkCoordinates("points[0].", 10.8, 106.7)).isEmpty();
        assertThat(OrderValidator.checkCoordinates("points[0].", -90.0, 180.0)).isEmpty();
        assertThat(OrderValidator.checkCoordinates("points[0].", null, null)).isEmpty();
    }

    @Test
    void BUG002_rejectsCoordinatesOutsideWgs84() {
        var violations = OrderValidator.checkCoordinates("points[1].", 999.0, -180.5);
        assertThat(violations).extracting(FieldViolation::field).containsExactly("points[1].lat", "points[1].lng");
        assertThat(codes(violations)).containsExactly("INVALID_LAT", "INVALID_LNG");
        assertThat(codes(OrderValidator.checkCoordinates("", Double.NaN, Double.NaN)))
                .containsExactly("INVALID_LAT", "INVALID_LNG");
    }

    private List<FieldViolation> validate(UUID customer, UUID contract, List<PointDraft> points) {
        return OrderValidator.validate(customer, contract, points, List.of(), refs);
    }

    private static List<String> codes(List<FieldViolation> violations) {
        return violations.stream().map(FieldViolation::code).toList();
    }

    @Test
    void BR01_rejectsPartyOfOtherCustomer() {
        var violations = validate(OTHER_CUSTOMER, null, List.of(pickup(1), delivery(2)));

        assertThat(codes(violations)).contains("PARTY_CUSTOMER_MISMATCH");
    }

    @Test
    void BR01_acceptsPartyOfSameCustomerAndManualAddress() {
        assertThat(validate(CUSTOMER, null, List.of(pickup(1), delivery(2)))).isEmpty();
    }

    @Test
    void BR01_acceptsManualAddress() {
        var points = List.of(
                new PointDraft((short) 1, OrderPointType.PICKUP, null, null, "Kho A", null, null),
                new PointDraft((short) 2, OrderPointType.DELIVERY, null, null, "Kho B", null, null));

        assertThat(validate(CUSTOMER, null, points)).isEmpty();
    }

    @Test
    void BR01_rejectsPointWithoutPartyLocationOrAddress() {
        var points =
                List.of(new PointDraft((short) 1, OrderPointType.PICKUP, null, null, " ", null, null), delivery(2));

        assertThat(codes(validate(CUSTOMER, null, points))).contains("ADDRESS_REQUIRED");
    }

    @Test
    void BR01_rejectsContractOfOtherCustomerAndUnknownCustomer() {
        assertThat(codes(validate(OTHER_CUSTOMER, CONTRACT, List.of(delivery(1), delivery(2)))))
                .contains("CONTRACT_CUSTOMER_MISMATCH");
        assertThat(codes(validate(UUID.randomUUID(), null, List.of(pickup(1), delivery(2)))))
                .contains("INVALID_CUSTOMER");
        assertThat(validate(CUSTOMER, CONTRACT, List.of(pickup(1), delivery(2))))
                .isEmpty();
    }

    @Test
    void BR01_rejectsUnknownLocation() {
        var points = List.of(
                pickup(1),
                new PointDraft((short) 2, OrderPointType.DELIVERY, null, UUID.randomUUID(), null, null, null));

        assertThat(codes(validate(CUSTOMER, null, points))).contains("LOCATION_NOT_FOUND");
    }

    @Test
    void BR02_requiresPickupAndDelivery() {
        assertThat(codes(validate(CUSTOMER, null, List.of(pickup(1), pickup(2)))))
                .contains("DELIVERY_REQUIRED");
        assertThat(codes(validate(CUSTOMER, null, List.of(delivery(1), delivery(2)))))
                .contains("PICKUP_REQUIRED");
        assertThat(codes(validate(CUSTOMER, null, List.of()))).contains("MIN_POINTS");
    }

    @Test
    void BR02_pickupBeforeDelivery() {
        assertThat(codes(validate(CUSTOMER, null, List.of(delivery(1), pickup(2)))))
                .contains("PICKUP_BEFORE_DELIVERY");
        assertThat(validate(CUSTOMER, null, List.of(pickup(1), pickup(2), delivery(3), delivery(4))))
                .isEmpty();
    }

    @Test
    void BR02_windowFromBeforeTo() {
        var bad = new PointDraft((short) 2, OrderPointType.DELIVERY, null, null, "Kho B", T0, T0);
        var good = new PointDraft((short) 2, OrderPointType.DELIVERY, null, null, "Kho B", T0, T0.plusSeconds(3600));

        assertThat(codes(validate(CUSTOMER, null, List.of(pickup(1), bad)))).contains("INVALID_TIME_WINDOW");
        assertThat(validate(CUSTOMER, null, List.of(pickup(1), good))).isEmpty();
    }

    @Test
    void BR02_itemQuantityMustBePositive() {
        var items = List.of(new ItemDraft((short) 1, "Gạo", "bao", BigDecimal.ZERO, null, null));

        var violations = OrderValidator.validate(CUSTOMER, null, List.of(pickup(1), delivery(2)), items, refs);

        assertThat(codes(violations)).contains("POSITIVE_REQUIRED");
    }

    /** Đ-77: chỉ có một trong hai số thì toạ độ bị bỏ mà người gọi không biết. */
    @Test
    void rejectsHalfACoordinate() {
        var violations = OrderValidator.checkCoordinates("points[0].", 10.78, null);
        assertThat(violations).extracting(FieldViolation::field).containsExactly("points[0].lng");
        assertThat(codes(violations)).containsExactly("COORDINATE_PAIR_REQUIRED");
        assertThat(OrderValidator.checkCoordinates("points[0].", null, 106.7))
                .extracting(FieldViolation::field)
                .containsExactly("points[0].lat");
    }

    /** Đ-77: số không vừa cột {@code numeric} phải là lỗi của ô nhập, không phải lỗi 500. */
    @Test
    void rejectsAmountsThatDoNotFitTheColumns() {
        assertThat(codes(OrderValidator.checkTotals("total.", new BigDecimal("1E20"), new BigDecimal("1E9"), 1, 1)))
                .containsExactly("TOO_LARGE", "TOO_LARGE");

        var item = new OrderValidator.ItemDraft(
                (short) 1, "Gạo", "bao", new BigDecimal("1E9"), new BigDecimal("1E10"), new BigDecimal("1E9"));
        assertThat(OrderValidator.validate(CUSTOMER, null, List.of(pickup(1), delivery(2)), List.of(item), refs))
                .extracting(v -> v.field() + ":" + v.code())
                .containsExactly(
                        "items[0].quantity:TOO_LARGE", "items[0].weightKg:TOO_LARGE", "items[0].volumeM3:TOO_LARGE");
    }
}
