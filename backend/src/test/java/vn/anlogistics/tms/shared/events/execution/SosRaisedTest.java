package vn.anlogistics.tms.shared.events.execution;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.modulith.events.core.EventSerializer;
import org.springframework.util.ClassUtils;

/** TC-013-U3: outbox đọc được SOS do phiên bản khác ghi, với đúng cấu hình JSON của ứng dụng (từ chối trường lạ). */
class SosRaisedTest {

    private static final UUID ID = UUID.fromString("019b4c1e-0000-7000-8000-000000000001");
    private static final String OLD_FIELDS = """
            "eventId":"%1$s","occurredAt":"2026-12-24T01:00:00Z","companyId":"%1$s","driverUserId":"%1$s",\
            "tripId":null,"incidentId":"%1$s","sourceEventId":"%1$s\"""".formatted(ID);

    @Test
    void readsAnEventWrittenBeforeTheNewFields() {
        withSerializer(serializer -> {
            var event = serializer.deserialize("{" + OLD_FIELDS + "}", SosRaised.class);

            assertThat(event.driverUserId()).isEqualTo(ID);
            assertThat(event.outsideShift()).isNull();
            assertThat(event.pressedAt()).isNull();
        });
    }

    @Test
    void readsAnEventWithAFieldOfALaterVersion() {
        withSerializer(serializer -> {
            var event = serializer.deserialize("{" + OLD_FIELDS + ",\"laterField\":1}", SosRaised.class);

            assertThat(event.driverUserId()).isEqualTo(ID);
        });
    }

    @Test
    void keepsTheNewFields() {
        withSerializer(serializer -> {
            var event = new SosRaised(ID, Instant.EPOCH, ID, ID, null, ID, ID, true, Instant.EPOCH);

            assertThat(serializer.deserialize(serializer.serialize(event), SosRaised.class))
                    .isEqualTo(event);
        });
    }

    private static void withSerializer(Consumer<EventSerializer> check) {
        new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withConfiguration(AutoConfigurations.of(
                        JacksonAutoConfiguration.class,
                        // lớp của Modulith không public
                        ClassUtils.resolveClassName(
                                "org.springframework.modulith.events.jackson.JacksonEventSerializationConfiguration",
                                null)))
                .run(context -> check.accept(context.getBean(EventSerializer.class)));
    }
}
