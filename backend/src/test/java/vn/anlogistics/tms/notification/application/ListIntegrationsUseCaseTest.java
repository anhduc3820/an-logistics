package vn.anlogistics.tms.notification.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import vn.anlogistics.tms.notification.application.IntegrationView.Integration;
import vn.anlogistics.tms.notification.application.IntegrationView.State;
import vn.anlogistics.tms.notification.infrastructure.OutboundMessageStore;
import vn.anlogistics.tms.shared.CompanyContext;

/** TC-505-U1: cấu hình thành trạng thái; câu trả lời không mang khoá hay địa chỉ (ENG-505). */
class ListIntegrationsUseCaseTest {

    private static final Instant SENT = Instant.parse("2026-12-25T01:00:00Z");

    private final CompanyContext context = mock(CompanyContext.class);
    private final OutboundMessageStore messages = mock(OutboundMessageStore.class);
    private final UUID companyId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        when(context.requireCompanyId()).thenReturn(companyId);
        when(messages.lastOutcomes(companyId, "EMAIL")).thenReturn(new OutboundMessageStore.LastOutcomes(SENT, null));
    }

    private IntegrationView view(MockEnvironment environment, Integration name) {
        return new ListIntegrationsUseCase(context, environment, messages)
                .handle().stream().filter(v -> v.name() == name).findFirst().orElseThrow();
    }

    @Test
    void everythingIsOffWithoutConfiguration() {
        assertThat(new ListIntegrationsUseCase(context, new MockEnvironment(), messages).handle())
                .hasSize(Integration.values().length)
                .allSatisfy(v -> assertThat(v.state()).isEqualTo(State.OFF));
    }

    @Test
    void realProviderIsOnAndFakeIsOff() {
        var real = new MockEnvironment()
                .withProperty("tms.push.sender", "WebPush")
                .withProperty("tms.mail.sender", "ses")
                .withProperty("tms.geocoding.provider", "vietmap")
                .withProperty("tms.storage.mode", "s3");
        assertThat(view(real, Integration.PUSH).state()).isEqualTo(State.ON);
        assertThat(view(real, Integration.EMAIL))
                .isEqualTo(new IntegrationView(Integration.EMAIL, State.ON, SENT, null));
        assertThat(view(real, Integration.GEOCODING).state()).isEqualTo(State.ON);
        assertThat(view(real, Integration.FILE_STORAGE).state()).isEqualTo(State.ON);

        var fake = new MockEnvironment()
                .withProperty("tms.push.sender", "memory")
                .withProperty("tms.tracking.provider", "simulated");
        assertThat(view(fake, Integration.PUSH).state()).isEqualTo(State.OFF);
        assertThat(view(fake, Integration.VEHICLE_TRACKING).state()).isEqualTo(State.OFF);
    }

    @Test
    void answerCarriesNoSecret() {
        var environment = new MockEnvironment()
                .withProperty("tms.push.sender", "webpush")
                .withProperty("tms.push.vapid.private-key", "SECRET-KEY")
                .withProperty("tms.geocoding.vietmap.api-key", "SECRET-KEY")
                .withProperty("tms.mail.from", "sender@example.test");
        assertThat(new ListIntegrationsUseCase(context, environment, messages)
                        .handle()
                        .toString())
                .doesNotContain("SECRET-KEY", "example.test");
    }
}
