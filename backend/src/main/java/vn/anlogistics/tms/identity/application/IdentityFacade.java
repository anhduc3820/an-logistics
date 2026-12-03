package vn.anlogistics.tms.identity.application;

import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.anlogistics.tms.identity.IdentityApi;
import vn.anlogistics.tms.identity.infrastructure.UserAdminStore;

/** Cài đặt {@link IdentityApi} cho các phân hệ được phép gọi {@code identity} (tab 1 bảng phụ thuộc). */
@Component
class IdentityFacade implements IdentityApi {

    private final UserAdminStore userAdminStore;

    IdentityFacade(UserAdminStore userAdminStore) {
        this.userAdminStore = userAdminStore;
    }

    @Override
    public Set<UUID> branchIdsOf(UUID companyId, UUID userId) {
        return userAdminStore.branchesOfUser(companyId, userId);
    }
}
