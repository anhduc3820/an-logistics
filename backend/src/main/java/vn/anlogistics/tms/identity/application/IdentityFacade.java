package vn.anlogistics.tms.identity.application;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.anlogistics.tms.identity.IdentityApi;
import vn.anlogistics.tms.identity.domain.LocationConsentPolicy;
import vn.anlogistics.tms.identity.infrastructure.ConsentStore;
import vn.anlogistics.tms.identity.infrastructure.PushSubscriptionStore;
import vn.anlogistics.tms.identity.infrastructure.UserAdminStore;
import vn.anlogistics.tms.shared.security.Permission;

/** Cài đặt {@link IdentityApi} cho các phân hệ được phép gọi {@code identity} (tab 1 bảng phụ thuộc). */
@Component
class IdentityFacade implements IdentityApi {

    private final UserAdminStore userAdminStore;
    private final ConsentStore consentStore;

    private final PushSubscriptionStore pushStore;

    IdentityFacade(UserAdminStore userAdminStore, ConsentStore consentStore, PushSubscriptionStore pushStore) {
        this.pushStore = pushStore;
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

    @Override
    public List<PushSubscription> pushSubscriptionsOf(UUID companyId, UUID userId) {
        return pushStore.ofUser(companyId, userId).stream()
                .map(r -> new PushSubscription(
                        r.id(), PushChannel.valueOf(r.channel()), r.endpoint(), r.p256dh(), r.auth(), r.apnsToken()))
                .toList();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void removePushSubscription(UUID companyId, UUID subscriptionId) {
        pushStore.delete(companyId, subscriptionId);
    }
}
