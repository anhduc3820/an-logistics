package vn.anlogistics.tms;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

/** Ranh giới phân hệ theo bảng "Được gọi trực tiếp" ở tab 1 (ADR-01, ADR-24). */
class ModularityTests {

    static final ApplicationModules MODULES = ApplicationModules.of(TmsApplication.class);

    @Test
    void moduleBoundariesFollowTab1DependencyTable() {
        MODULES.verify();
    }

    @Test
    void hasFourteenModules() {
        assertThat(MODULES.stream().map(m -> m.getIdentifier().toString()))
                .containsExactlyInAnyOrder(
                        "shared",
                        "settings",
                        "identity",
                        "audit",
                        "notification",
                        "masterdata",
                        "fleet",
                        "order",
                        "dispatch",
                        "execution",
                        "tracking",
                        "documents",
                        "settlement",
                        "reporting");
    }
}
