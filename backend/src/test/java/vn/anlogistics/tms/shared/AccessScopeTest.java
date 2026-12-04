package vn.anlogistics.tms.shared;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AccessScopeTest {

    private static final UUID COMPANY_ID = UUID.fromString("00000000-0000-7000-8000-000000000001");
    private static final UUID BRANCH_A = UUID.fromString("00000000-0000-7000-8000-000000000101");

    @Test
    void emptyBranchSetMeansAllBranchesVisible() {
        var scope = AccessScope.company(COMPANY_ID).withBranches(Set.of());
        assertThat(scope.isBranchRestricted()).isFalse();
        assertThat(scope.branchIds()).isNull();
    }

    @Test
    void nonEmptyBranchSetRestrictsScope() {
        var scope = AccessScope.company(COMPANY_ID).withBranches(Set.of(BRANCH_A));
        assertThat(scope.isBranchRestricted()).isTrue();
        assertThat(scope.branchIds()).containsExactly(BRANCH_A);
    }
}
