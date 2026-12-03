package vn.anlogistics.tms.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import vn.anlogistics.tms.identity.domain.PasswordPolicy;
import vn.anlogistics.tms.identity.infrastructure.UserAuthStore;
import vn.anlogistics.tms.shared.Actor;
import vn.anlogistics.tms.shared.AuditRecord;
import vn.anlogistics.tms.shared.BusinessRuleViolation;
import vn.anlogistics.tms.shared.CompanyContext;
import vn.anlogistics.tms.shared.ErrorCode;

class ChangeOwnPasswordUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-12-03T10:00:00Z");
    private static final UUID COMPANY_ID = UUID.fromString("00000000-0000-7000-8000-000000000001");
    private static final UUID USER_ID = UUID.fromString("00000000-0000-7000-8000-000000000010");

    private CompanyContext context;
    private UserAuthStore authStore;
    private PasswordEncoder encoder;
    private ApplicationEventPublisher events;
    private ChangeOwnPasswordUseCase useCase;

    @BeforeEach
    void setUp() {
        context = mock(CompanyContext.class);
        authStore = mock(UserAuthStore.class);
        encoder = mock(PasswordEncoder.class);
        events = mock(ApplicationEventPublisher.class);
        useCase = new ChangeOwnPasswordUseCase(
                context, authStore, encoder, PasswordPolicy.defaultPolicy(), events, Clock.fixed(NOW, ZoneOffset.UTC));
        when(context.currentActor()).thenReturn(Optional.of(new Actor(USER_ID, COMPANY_ID, Set.of("DRIVER"))));
        when(authStore.findById(COMPANY_ID, USER_ID))
                .thenReturn(Optional.of(new UserAuthStore.AuthUserRow(
                        USER_ID, COMPANY_ID, "+84901234568", "A", "old-hash", true, "ACTIVE", 0, null, 0)));
    }

    @Test
    void rejectsWrongCurrentPassword() {
        when(encoder.matches("wrong", "old-hash")).thenReturn(false);

        assertThatThrownBy(() -> useCase.handle(new ChangeOwnPasswordUseCase.Command("wrong", "AnLog!2026#New")))
                .isInstanceOf(BusinessRuleViolation.class)
                .satisfies(ex -> {
                    var v = (BusinessRuleViolation) ex;
                    assertThat(v.code()).isEqualTo(ErrorCode.VALIDATION_FAILED);
                    assertThat(v.details().getFirst().code()).isEqualTo("INVALID_CURRENT_PASSWORD");
                });
    }

    @Test
    void updatesPasswordClearsMustChangeFlagAndAudits() {
        when(encoder.matches("old-pass", "old-hash")).thenReturn(true);
        when(encoder.encode("AnLog!2026#New")).thenReturn("new-hash");

        useCase.handle(new ChangeOwnPasswordUseCase.Command("old-pass", "AnLog!2026#New"));

        verify(authStore).updatePassword(COMPANY_ID, USER_ID, "new-hash", false, NOW, USER_ID);
        verify(events).publishEvent(any(AuditRecord.class));
    }
}
