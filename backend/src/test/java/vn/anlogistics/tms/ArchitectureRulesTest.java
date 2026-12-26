package vn.anlogistics.tms;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaConstructorCall;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Quy tắc kiến trúc mà Modulith không kiểm (tab 9 § Chiến lược kiểm thử, dòng Kiến trúc; ADR-01, ADR-24).
 * Các luật "mỗi use case đúng một đánh dấu quyền" ở {@link UseCaseRules} (ADR-23).
 */
@AnalyzeClasses(packages = "vn.anlogistics.tms", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureRulesTest {

    private static final String ROOT = "vn.anlogistics.tms.";
    private static final Pattern MODULE = Pattern.compile("^vn\\.anlogistics\\.tms\\.([a-z]+)(\\..*)?$");
    private static final Pattern EVENTS_OWNER =
            Pattern.compile("^vn\\.anlogistics\\.tms\\.shared\\.events\\.([a-z]+)(\\..*)?$");
    private static final Set<String> INTERNAL = Set.of("web", "application", "domain", "infrastructure");
    private static final Set<String> WALL_CLOCK_OWNERS = Set.of(
            "java.time.Instant",
            "java.time.LocalDateTime",
            "java.time.LocalDate",
            "java.time.LocalTime",
            "java.time.ZonedDateTime",
            "java.time.OffsetDateTime",
            "java.time.OffsetTime",
            "java.time.YearMonth",
            "java.time.Year",
            "java.time.MonthDay");

    @ArchTest
    static final ArchRule domainHasNoSpring = noClasses()
            .that()
            .resideInAPackage("..domain..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("org.springframework..")
            .allowEmptyShould(true)
            .because("domain/ không import Spring (tab 9 § Quy ước máy chủ)");

    @ArchTest
    static final ArchRule noWallClockCalls = classes()
            .that()
            .doNotHaveSimpleName("ClockConfig")
            .should(notCallWallClock())
            .allowEmptyShould(true)
            .because("thời gian lấy từ Clock được tiêm vào (tab 9 § Quy ước máy chủ)");

    @ArchTest
    static final ArchRule schedulerLockedJobsReturnNoPrimitive = methods()
            .that()
            .areAnnotatedWith("net.javacrumbs.shedlock.spring.annotation.SchedulerLock")
            .should(new ArchCondition<JavaMethod>("return void or an object") {
                @Override
                public void check(JavaMethod method, ConditionEvents events) {
                    var type = method.getRawReturnType();
                    if (type.isPrimitive() && !type.getName().equals("void")) {
                        events.add(SimpleConditionEvent.violated(method, method.getFullName() + " returns " + type));
                    }
                }
            })
            .because("ShedLock ném LockingNotSupportedException khi khoá method trả kiểu nguyên thuỷ");

    @ArchTest
    static final ArchRule noMethodSecurityAnnotations = noClasses()
            .should()
            .dependOnClassesThat()
            .haveFullyQualifiedName("org.springframework.security.access.prepost.PreAuthorize")
            .orShould()
            .dependOnClassesThat()
            .haveFullyQualifiedName("org.springframework.security.access.prepost.PostAuthorize")
            .orShould()
            .dependOnClassesThat()
            .haveFullyQualifiedName("org.springframework.security.access.annotation.Secured")
            .orShould()
            .dependOnClassesThat()
            .haveFullyQualifiedName("jakarta.annotation.security.RolesAllowed")
            .allowEmptyShould(true)
            .because("quyền do jCasbin quyết định qua đánh dấu của use case (ADR-18, ADR-23)");

    @ArchTest
    static final ArchRule transactionalClassesOnlyInApplication = classes()
            .that()
            .areAnnotatedWith("org.springframework.transaction.annotation.Transactional")
            .or()
            .areAnnotatedWith("jakarta.transaction.Transactional")
            .should()
            .resideInAPackage("..application..")
            .allowEmptyShould(true)
            .because("@Transactional chỉ ở tầng application/ (tab 9 § Quy ước máy chủ)");

    @ArchTest
    static final ArchRule transactionalMethodsOnlyInApplication = methods()
            .that()
            .areAnnotatedWith("org.springframework.transaction.annotation.Transactional")
            .or()
            .areAnnotatedWith("jakarta.transaction.Transactional")
            .should()
            .beDeclaredInClassesThat()
            .resideInAPackage("..application..")
            .allowEmptyShould(true)
            .because("@Transactional chỉ ở tầng application/ (tab 9 § Quy ước máy chủ)");

    @ArchTest
    static final ArchRule noLombok = noClasses()
            .should()
            .dependOnClassesThat()
            .resideInAPackage("lombok..")
            .allowEmptyShould(true)
            .because("không dùng Lombok (tab 9)");

    @ArchTest
    static final ArchRule eventsCreatedOnlyByOwningModule = classes()
            .should(notConstructEventsOfOtherModule())
            .allowEmptyShould(true)
            .because("chỉ phân hệ chủ tạo và phát sự kiện thuộc shared.events.<phân hệ> (ADR-24)");

    @ArchTest
    static final ArchRule noAccessToOtherModulesInternals = classes()
            .should(notAccessInternalsOfOtherModule())
            .allowEmptyShould(true)
            .because("chỉ <Module>Api là công khai; web/application/domain/infrastructure là nội bộ (tab 1)");

    @ArchTest
    static final ArchRule useCasesHaveExactlyOneMarker = UseCaseRules.useCasesHaveExactlyOneMarker;

    @ArchTest
    static final ArchRule inheritedUseCaseMethodsAreMarked = UseCaseRules.inheritedUseCaseMethodsAreMarked;

    @ArchTest
    static final ArchRule backgroundMethodsAreSystemOnly = UseCaseRules.backgroundMethodsAreSystemOnly;

    @ArchTest
    static final ArchRule requiresPermissionNamesAPermission = UseCaseRules.requiresPermissionNamesAPermission;

    @ArchTest
    static final ArchRule markedMethodsAreProxyable = UseCaseRules.markedMethodsAreProxyable;

    @ArchTest
    static final ArchRule markedMethodsAreNeverCalledFromTheirOwnClass =
            UseCaseRules.markedMethodsAreNeverCalledFromTheirOwnClass;

    @ArchTest
    static final ArchRule backgroundMethodsAreNeverCalledDirectly =
            UseCaseRules.backgroundMethodsAreNeverCalledDirectly;

    @ArchTest
    static final ArchRule webNeverCallsSystemOnly = UseCaseRules.webNeverCallsSystemOnly;

    @ArchTest
    static final ArchRule webCallsOnlyMarkedUseCases = UseCaseRules.webCallsOnlyMarkedUseCases;

    /** BUG-001: thiếu {@code @Valid} thì ràng buộc của thân yêu cầu không chạy và lỗi nhập thành lỗi 500. */
    @ArchTest
    static final ArchRule requestBodiesAreValidated = UseCaseRules.requestBodiesAreValidated;

    @ArchTest
    static final ArchRule webStaysOutOfPersistence = UseCaseRules.webStaysOutOfPersistence;

    @ArchTest
    static final ArchRule endpointCallsItsDeclaredUseCase = UseCaseRules.endpointCallsItsDeclaredUseCase;

    // Điều kiện dưới đây báo vi phạm khi gặp lời gọi sai, nên luật phải dùng classes().should(...), không dùng
    // noClasses() (noClasses đảo ngược kết quả của điều kiện tự viết).
    private static ArchCondition<JavaClass> notCallWallClock() {
        return new ArchCondition<>("not call a wall-clock now() method") {
            @Override
            public void check(JavaClass item, ConditionEvents events) {
                for (JavaMethodCall call : item.getMethodCallsFromSelf()) {
                    var owner = call.getTargetOwner().getName();
                    var name = call.getName();
                    // now(Clock) với Clock được tiêm vào là cách đúng; chỉ cấm now() và now(ZoneId)
                    boolean takesClock = call.getTarget().getRawParameterTypes().stream()
                            .anyMatch(type -> type.isEquivalentTo(java.time.Clock.class));
                    boolean wallClock = ("now".equals(name) && WALL_CLOCK_OWNERS.contains(owner) && !takesClock)
                            || ("java.lang.System".equals(owner) && "currentTimeMillis".equals(name));
                    if (wallClock) {
                        events.add(SimpleConditionEvent.violated(call, call.getDescription()));
                    }
                }
            }
        };
    }

    private static ArchCondition<JavaClass> notConstructEventsOfOtherModule() {
        return new ArchCondition<>("not construct an event of shared.events of another module") {
            @Override
            public void check(JavaClass item, ConditionEvents events) {
                var callerModule = moduleOf(item.getPackageName());
                for (JavaConstructorCall call : item.getConstructorCallsFromSelf()) {
                    Matcher owner = EVENTS_OWNER.matcher(call.getTargetOwner().getPackageName());
                    if (owner.matches() && !Optional.of(owner.group(1)).equals(callerModule)) {
                        events.add(SimpleConditionEvent.violated(call, call.getDescription()));
                    }
                }
            }
        };
    }

    private static ArchCondition<JavaClass> notAccessInternalsOfOtherModule() {
        return new ArchCondition<>("not access web/application/domain/infrastructure of another module") {
            @Override
            public void check(JavaClass item, ConditionEvents events) {
                var callerModule = moduleOf(item.getPackageName());
                item.getDirectDependenciesFromSelf().forEach(dependency -> {
                    var targetPackage = dependency.getTargetClass().getPackageName();
                    if (!targetPackage.startsWith(ROOT)) {
                        return;
                    }
                    var targetModule = moduleOf(targetPackage);
                    if (targetModule.isEmpty() || targetModule.equals(callerModule)) {
                        return;
                    }
                    var rest = targetPackage.substring((ROOT + targetModule.get()).length());
                    if (rest.startsWith(".")) {
                        var firstSegment = rest.substring(1).split("\\.")[0];
                        if (INTERNAL.contains(firstSegment)) {
                            events.add(SimpleConditionEvent.violated(dependency, dependency.getDescription()));
                        }
                    }
                });
            }
        };
    }

    private static Optional<String> moduleOf(String packageName) {
        Matcher m = MODULE.matcher(packageName);
        return m.matches() ? Optional.of(m.group(1)) : Optional.empty();
    }
}
