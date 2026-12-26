package vn.anlogistics.tms.fleet.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import vn.anlogistics.tms.fleet.infrastructure.DriverStore;
import vn.anlogistics.tms.identity.IdentityApi;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.security.Permission;

/** Hồ sơ tài xế chỉ lập cho tài khoản dùng được ứng dụng tài xế (Đ-77). */
class CreateDriverUseCaseTest {

    @Test
    void refusesAnAccountThatCannotUseTheDriverApp() {
        var company = UUID.randomUUID();
        var user = UUID.randomUUID();
        var context = mock(CompanyContext.class);
        when(context.requireCompanyId()).thenReturn(company);
        when(context.currentActor())
                .thenReturn(Optional.of(new Actor(UUID.randomUUID(), company, Set.of("DISPATCHER"))));
        var identity = mock(IdentityApi.class);
        when(identity.findUserProfile(company, user))
                .thenReturn(Optional.of(new IdentityApi.UserProfile(user, "Kế toán Thử", "+84900000000", true)));
        when(identity.userIdsWithPermission(company, Permission.DRIVER_SELF)).thenReturn(List.of(UUID.randomUUID()));
        var store = mock(DriverStore.class);
        var useCase = new CreateDriverUseCase(context, identity, store, mock(ApplicationEventPublisher.class));

        assertThatThrownBy(() -> useCase.handle(new CreateDriverUseCase.Command(null, user, null, null)))
                .isInstanceOfSatisfying(
                        BusinessRuleViolation.class,
                        ex -> assertThat(ex.details())
                                .extracting(v -> v.field() + ":" + v.code())
                                .containsExactly("userId:NOT_A_DRIVER_ACCOUNT"));
        verifyNoInteractions(store);
    }
}
