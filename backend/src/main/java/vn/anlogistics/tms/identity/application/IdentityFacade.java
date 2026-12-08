package vn.anlogistics.tms.identity.application;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.identity.IdentityApi;
import vn.anlogistics.tms.identity.domain.LocationConsentPolicy;
import vn.anlogistics.tms.identity.infrastructure.ConsentStore;
import vn.anlogistics.tms.identity.infrastructure.UserAdminStore;
import vn.anlogistics.tms.shared.security.Permission;

/** Cài đặt {@link IdentityApi} cho các phân hệ được phép gọi {@code identity} (tab 1 bảng phụ thuộc). */
@Component
class IdentityFacade implements IdentityApi {

    private final UserAdminStore userAdminStore;
    private final ConsentStore consentStore;

    IdentityFacade(UserAdminStore userAdminStore, ConsentStore consentStore) {
        this.userAdminStore = userAdminStore;
        this.consentStore = consentStore;
    }

    @Override
    public Set<UUID> branchIdsOf(UUID companyId, UUID userId) {
        return userAdminStore.branchesOfUser(companyId, userId);
    }

    @Override
    public boolean hasActiveLocationConsent(UUID companyId, UUID userId) {
        return consentStore
                .findActive(companyId, userId)
                .filter(row -> LocationConsentPolicy.isEffectiveFor(
                        row.policyVersion(), row.withdrawnAt(), LocationConsentPolicy.CURRENT_VERSION))
                .isPresent();
    }

    @Override
    public Optional<UserProfile> findUserProfile(UUID companyId, UUID userId) {
        return userAdminStore
                .findById(companyId, userId)
                .map(u -> new UserProfile(u.id(), u.fullName(), u.phone(), "ACTIVE".equals(u.status())));
    }

    @Override
    public List<UUID> userIdsWithPermission(UUID companyId, Permission permission) {
        return userAdminStore.activeUserIdsWithPermission(companyId, permission.code());
    }
}
