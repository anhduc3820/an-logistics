package vn.anlogistics.tms.fleet.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class AssignmentDocumentsTest {

    private static final LocalDate LAST_DAY = LocalDate.of(2026, 12, 10);

    private static final AssignmentDocuments.Type INSPECTION =
            new AssignmentDocuments.Type("INSPECTION", "Đăng kiểm", "VEHICLE", true, true, List.of(), false);
    private static final AssignmentDocuments.Type BADGE = new AssignmentDocuments.Type(
            "BADGE", "Phù hiệu", "VEHICLE", true, true, List.of("TRUCK", "TRACTOR"), false);

    @Test
    void BR07_validThroughTheLastDayOfTheTrip() {
        assertThat(missing("TRUCK", List.of(INSPECTION), doc("INSPECTION", LAST_DAY)))
                .isEmpty();
    }

    @Test
    void BR07_expiringDuringTheTripBlocks() {
        assertThat(missing("TRUCK", List.of(INSPECTION), doc("INSPECTION", LAST_DAY.minusDays(1))))
                .containsExactly("Đăng kiểm");
    }

    @Test
    void BR07_requiredTypeWithoutAnyRecordBlocks() {
        assertThat(missing("TRUCK", List.of(INSPECTION))).containsExactly("Đăng kiểm");
    }

    @Test
    void BR07_renewedRecordWinsOverTheOldOne() {
        assertThat(missing(
                        "TRUCK",
                        List.of(INSPECTION),
                        doc("INSPECTION", LAST_DAY.minusYears(1)),
                        doc("INSPECTION", LAST_DAY.plusYears(1))))
                .isEmpty();
    }

    @Test
    void BR07_typeNotAppliedToThisKindIsIgnored() {
        assertThat(missing("TRAILER", List.of(BADGE))).isEmpty();
        assertThat(missing("TRACTOR", List.of(BADGE))).containsExactly("Phù hiệu");
    }

    @Test
    void BR07_nonBlockingArchivedDriverAndNoExpiryTypesAreIgnored() {
        var types = List.of(
                new AssignmentDocuments.Type("HULL", "Vật chất", "VEHICLE", true, false, List.of(), false),
                new AssignmentDocuments.Type("OLD", "Cũ", "VEHICLE", true, true, List.of(), true),
                new AssignmentDocuments.Type("DRIVER_LICENSE", "GPLX", "DRIVER", true, true, List.of(), false),
                new AssignmentDocuments.Type("REGISTRATION", "Đăng ký", "VEHICLE", false, true, List.of(), false));

        assertThat(missing("TRUCK", types)).isEmpty();
    }

    private static AssignmentDocuments.Doc doc(String type, LocalDate expiresOn) {
        return new AssignmentDocuments.Doc(type, expiresOn);
    }

    private static List<String> missing(
            String kind, List<AssignmentDocuments.Type> types, AssignmentDocuments.Doc... docs) {
        return AssignmentDocuments.missing(kind, types, List.of(docs), LAST_DAY);
    }
}
