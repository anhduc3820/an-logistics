package vn.anlogistics.tms.settlement.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.ErrorCode;

class SettlementPeriodDomainTest {

    @Test
    void BR24_canonicalJsonProducesSameSha256RegardlessOfKeyOrderAndTrailingZeros() {
        String jsonA = "{\"b\":120.50,\"a\":{\"y\":[1,2.0],\"x\":\"Gạo thơm \\\"ST25\\\"\"}}";
        String jsonB = "{ \"a\" : { \"x\" : \"Gạo thơm \\\"ST25\\\"\", \"y\" : [ 1, 2 ] }, \"b\" : 120.5 }";

        assertThat(Checksum.canonicalizeJson(jsonA)).isEqualTo(Checksum.canonicalizeJson(jsonB));
        assertThat(Checksum.sha256CanonicalJson(jsonA)).hasSize(64).isEqualTo(Checksum.sha256CanonicalJson(jsonB));
    }

    @Test
    void BR25_requesterCannotApprove() {
        UUID accountant = UUID.randomUUID();
        UUID director = UUID.randomUUID();

        assertThatThrownBy(() -> SettlementPeriodPolicy.assertCanDecideReopen(
                        SettlementPeriodStatus.REOPEN_REQUESTED, ReopenRequestStatus.PENDING, accountant, accountant))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(e -> ((BusinessRuleViolation) e).code())
                .isEqualTo(ErrorCode.FORBIDDEN);

        // Người khác duyệt thì được
        SettlementPeriodPolicy.assertCanDecideReopen(
                SettlementPeriodStatus.REOPEN_REQUESTED, ReopenRequestStatus.PENDING, accountant, director);
    }

    @Test
    void BR25_reopenAndCloseCreatesNextVersion() {
        assertThat(SettlementPeriodPolicy.nextVersionOnClose(SettlementPeriodStatus.OPEN, 0))
                .isEqualTo(1);
        // Kỳ đã chốt không chốt lại được khi chưa mở lại
        assertThatThrownBy(() -> SettlementPeriodPolicy.nextVersionOnClose(SettlementPeriodStatus.CLOSED, 1))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(e -> ((BusinessRuleViolation) e).code())
                .isEqualTo(ErrorCode.INVALID_STATE_TRANSITION);

        // Đề nghị mở lại bắt buộc lý do nhóm REOPEN
        assertThatThrownBy(() -> SettlementPeriodPolicy.assertCanRequestReopen(
                        SettlementPeriodStatus.CLOSED, null, false, false, null))
                .isInstanceOf(BusinessRuleViolation.class)
                .extracting(e -> ((BusinessRuleViolation) e).code())
                .isEqualTo(ErrorCode.REASON_REQUIRED);

        SettlementPeriodPolicy.assertCanRequestReopen(SettlementPeriodStatus.CLOSED, "DATA_ERROR", true, false, null);

        // Sau khi BGĐ duyệt mở lại về OPEN, chốt lại ra phiên bản 2
        assertThat(SettlementPeriodPolicy.nextVersionOnClose(SettlementPeriodStatus.OPEN, 1))
                .isEqualTo(2);
    }

    @Test
    void BR25_oldVersionUnchangedAndDiffDetectsAddedRemovedAndChangedOrders() {
        UUID unchangedId = UUID.randomUUID();
        UUID changedId = UUID.randomUUID();
        UUID removedId = UUID.randomUUID();
        UUID addedId = UUID.randomUUID();

        var unchanged = sampleLine(unchangedId, "DH-2611-00001", new BigDecimal("100.0"), List.of());
        var changedV1 = sampleLine(changedId, "DH-2611-00002", new BigDecimal("120.0"), List.of());
        var removedV1 = sampleLine(removedId, "DH-2611-00003", new BigDecimal("80.0"), List.of());

        var changedV2 = sampleLine(changedId, "DH-2611-00002", new BigDecimal("145.5"), List.of(LineFlags.EDITED));
        var addedV2 = sampleLine(addedId, "DH-2611-00004", new BigDecimal("60.0"), List.of(LineFlags.LATE_ENTRY));

        var v1 = List.of(unchanged, changedV1, removedV1);
        var v2 = List.of(unchanged, changedV2, addedV2);

        var diff = VersionDiff.compare(1, v1, 2, v2);

        assertThat(diff.unchangedCount()).isEqualTo(1);
        assertThat(diff.changedCount()).isEqualTo(1);
        assertThat(diff.removedCount()).isEqualTo(1);
        assertThat(diff.addedCount()).isEqualTo(1);
        assertThat(v1.get(1).data().totalKm()).isEqualByComparingTo("120.0");
        var changedDiff = diff.diffs().stream()
                .filter(d -> d.orderId().equals(changedId))
                .findFirst()
                .orElseThrow();
        assertThat(changedDiff.kind()).isEqualTo(VersionDiff.ChangeKind.CHANGED);
        assertThat(changedDiff.changes())
                .extracting(VersionDiff.FieldChange::field)
                .contains("totalKm", "flags");
    }

    @Test
    void BR24_onlyAnOpenDiscrepancyIsIgnoredAndNeedsANote() {
        assertThatCode(() -> SettlementPeriodPolicy.assertCanIgnoreDiscrepancy(DiscrepancyStatus.OPEN, "Khách đồng ý"))
                .doesNotThrowAnyException();
        for (String note : new String[] {null, "  "}) {
            assertThatThrownBy(() -> SettlementPeriodPolicy.assertCanIgnoreDiscrepancy(DiscrepancyStatus.OPEN, note))
                    .isInstanceOfSatisfying(
                            BusinessRuleViolation.class,
                            e -> assertThat(e.code()).isEqualTo(ErrorCode.REASON_REQUIRED));
        }
        for (var status : List.of(DiscrepancyStatus.RESOLVED, DiscrepancyStatus.IGNORED)) {
            assertThatThrownBy(() -> SettlementPeriodPolicy.assertCanIgnoreDiscrepancy(status, "Khách đồng ý"))
                    .isInstanceOfSatisfying(
                            BusinessRuleViolation.class,
                            e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID_STATE_TRANSITION));
        }
    }

    private static StatementVersionLine sampleLine(UUID orderId, String code, BigDecimal totalKm, List<String> flags) {
        return new StatementVersionLine(
                orderId,
                UUID.randomUUID(),
                flags,
                new StatementLineData(
                        orderId,
                        code,
                        "PO-1",
                        "DELIVERY",
                        "DONE",
                        Instant.parse("2026-11-10T10:00:00Z"),
                        false,
                        null,
                        null,
                        null,
                        List.of(),
                        UUID.randomUUID(),
                        "CX-2611-00001",
                        "OWN",
                        false,
                        "51C-000.01",
                        "Xe 5 tấn",
                        List.of(),
                        List.of("Kho A"),
                        List.of("Đại lý B"),
                        2,
                        totalKm,
                        null,
                        null,
                        0,
                        new BigDecimal("1000"),
                        null,
                        10,
                        null,
                        0,
                        0,
                        List.of(),
                        "RECEIVED_BY_OFFICE",
                        Instant.parse("2026-11-12T03:00:00Z"),
                        List.of()));
    }
}
