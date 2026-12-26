package vn.anlogistics.tms;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaAccess;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import jakarta.validation.Valid;
import java.lang.annotation.Annotation;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Stream;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.annotation.Schedules;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.web.bind.annotation.RequestBody;
import vn.anlogistics.tms.shared.security.AuthenticatedOnly;
import vn.anlogistics.tms.shared.security.PublicEndpoint;
import vn.anlogistics.tms.shared.security.RequiresPermission;
import vn.anlogistics.tms.shared.security.SystemOnly;
import vn.anlogistics.tms.shared.security.UseCaseEndpoint;

/**
 * Luật cho bốn đánh dấu quyền (tab 9 § Chiến lược kiểm thử, ADR-23, Đ-25). Use case là: phương thức việc nền hoặc nơi
 * nhận sự kiện; hoặc phương thức không private trong {@code ..application..} thuộc lớp {@code *UseCase} (public, kể cả
 * kế thừa) hay mở giao dịch. Ngoại lệ (Đ-32): giao dịch {@code MANDATORY} chạy trong giao dịch của use case khác, và ba
 * dịch vụ kỹ thuật của {@code shared}. Các luật còn lại chặn đường đi vòng qua proxy, là nơi quyền được kiểm.
 */
final class UseCaseRules {

    private static final List<Class<? extends Annotation>> MARKERS =
            List.of(RequiresPermission.class, AuthenticatedOnly.class, PublicEndpoint.class, SystemOnly.class);
    private static final String ROOT = "vn.anlogistics.tms.";
    /** Chạy trước hoặc trong use case, không phải điểm vào của người dùng. */
    private static final Set<String> TECHNICAL_SERVICES = Set.of(
            ROOT + "shared.application.IdempotencyStore",
            ROOT + "shared.application.JdbcCodeGenerator",
            ROOT + "shared.application.ProcessedEvents");

    private static final Set<String> PERSISTENCE_TYPES = Set.of(
            "org.springframework.jdbc.core.simple.JdbcClient",
            "org.springframework.jdbc.core.JdbcTemplate",
            "org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate",
            "jakarta.persistence.EntityManager");
    /** Đúng cách Spring tìm giao dịch: phương thức, lớp, lớp cha, annotation ghép, cả phương thức không public. */
    private static final AnnotationTransactionAttributeSource TRANSACTIONS =
            new AnnotationTransactionAttributeSource(false);

    private UseCaseRules() {}

    static final ArchRule useCasesHaveExactlyOneMarker = methods()
            .that(describe("are use cases", UseCaseRules::isUseCase))
            .should(satisfy("carry exactly one of the four permission markers", method -> markers(method) == 1))
            .allowEmptyShould(true)
            .because("mỗi use case có đúng một đánh dấu quyền (ADR-23)");

    static final ArchRule inheritedUseCaseMethodsAreMarked = classes()
            .should(markInheritedPublicMethods())
            .allowEmptyShould(true)
            .because("phương thức public kế thừa cũng là lối vào use case (ADR-23)");

    static final ArchRule backgroundMethodsAreSystemOnly = methods()
            .that(describe("run in the background", UseCaseRules::isBackground))
            .should(satisfy("be @SystemOnly", method -> method.isAnnotatedWith(SystemOnly.class)))
            .allowEmptyShould(true)
            .because("việc nền và nơi nhận sự kiện chỉ gọi use case @SystemOnly (Đ-25)");

    static final ArchRule requiresPermissionNamesAPermission = methods()
            .that(describe("are @RequiresPermission", m -> m.isAnnotatedWith(RequiresPermission.class)))
            .should(satisfy("name at least one permission", method -> {
                var required = method.getAnnotationOfType(RequiresPermission.class);
                return required.value().length + required.anyOf().length > 0;
            }))
            .allowEmptyShould(true)
            .because("đánh dấu trống thì không ai gọi được");

    static final ArchRule markedMethodsAreProxyable = methods()
            .that(describe("carry a permission marker", m -> markers(m) > 0))
            .should(satisfy("be a concrete method a proxy can intercept", method -> {
                var modifiers = method.getModifiers();
                return Stream.of(JavaModifier.PRIVATE, JavaModifier.STATIC, JavaModifier.FINAL, JavaModifier.ABSTRACT)
                                .noneMatch(modifiers::contains)
                        && !method.getOwner().isInterface()
                        && !method.getOwner().getModifiers().contains(JavaModifier.FINAL);
            }))
            .allowEmptyShould(true)
            .because("proxy chỉ chặn phương thức của lớp cài, không private, static, final; nếu không quyền bị bỏ qua");

    static final ArchRule markedMethodsAreNeverCalledFromTheirOwnClass = classes()
            .should(notUse(
                    "call its own marked method",
                    origin -> true,
                    (use, target) -> markers(target) > 0 && use.getOriginOwner().equals(target.getOwner())))
            .allowEmptyShould(true)
            .because("tự gọi trong lớp không đi qua proxy nên không kiểm quyền");

    static final ArchRule backgroundMethodsAreNeverCalledDirectly = classes()
            .should(notUse("call a background method", origin -> true, (use, target) -> isBackground(target)))
            .allowEmptyShould(true)
            .because("việc nền chỉ do bộ lập lịch hoặc sự kiện gọi; gọi tay từ luồng khác có thể chạy như SYSTEM");

    static final ArchRule webNeverCallsSystemOnly = classes()
            .should(notUse(
                    "call a @SystemOnly method from web/",
                    origin -> inPackage(origin, "web"),
                    (use, target) -> target.isAnnotatedWith(SystemOnly.class)))
            .allowEmptyShould(true)
            .because("@SystemOnly chỉ dành cho việc nền và nơi nhận sự kiện (ADR-23)");

    static final ArchRule webCallsOnlyMarkedUseCases = classes()
            .should(notUse(
                    "call an unmarked application service from web/",
                    origin -> inPackage(origin, "web"),
                    (use, target) -> isApplicationService(target.getOwner()) && markers(target) == 0))
            .allowEmptyShould(true)
            .because("quyền kiểm ở use case, nên web/ chỉ gọi phương thức có đánh dấu (tab 7 § Quyền, Đ-32)");

    static final ArchRule webStaysOutOfPersistence = noClasses()
            .that()
            .resideInAPackage("..web..")
            .should()
            .dependOnClassesThat(DescribedPredicate.describe(
                    "are persistence types or infrastructure of the system",
                    target -> PERSISTENCE_TYPES.contains(target.getName())
                            || (target.getName().startsWith(ROOT) && inPackage(target, "infrastructure"))))
            .allowEmptyShould(true)
            .because("web/ đọc dữ liệu qua use case, nơi quyền được kiểm (Đ-32)");

    static final ArchRule requestBodiesAreValidated = methods()
            .that(describe(
                    "take a @RequestBody",
                    m -> m.getParameters().stream().anyMatch(p -> p.isAnnotatedWith(RequestBody.class))))
            .should(satisfy(
                    "mark every @RequestBody with @Valid",
                    method -> method.getParameters().stream()
                            .filter(p -> p.isAnnotatedWith(RequestBody.class))
                            .allMatch(p -> p.isAnnotatedWith(Valid.class))))
            .allowEmptyShould(true)
            .because("thiếu @Valid thì ràng buộc của thân yêu cầu không chạy và lỗi nhập thành lỗi 500 (BUG-001)");

    static final ArchRule endpointCallsItsDeclaredUseCase = methods()
            .that(describe("are @UseCaseEndpoint", m -> m.isAnnotatedWith(UseCaseEndpoint.class)))
            .should(satisfy("call the use case they declare", method -> {
                var declared = method.getAnnotationOfType(UseCaseEndpoint.class).value();
                return method.getMethodCallsFromSelf().stream()
                        .anyMatch(call -> call.getTargetOwner().isEquivalentTo(declared));
            }))
            .allowEmptyShould(true)
            .because("x-permission lấy từ use case khai ở endpoint, nên phải đúng use case được gọi");

    static boolean isUseCase(JavaMethod method) {
        if (isBackground(method)) {
            return true;
        }
        var owner = method.getOwner();
        if (!inPackage(owner, "application")
                || method.getModifiers().contains(JavaModifier.PRIVATE)
                || isGenerated(method)) {
            return false;
        }
        if (isUseCaseClass(owner) && method.getModifiers().contains(JavaModifier.PUBLIC)) {
            return true;
        }
        return !TECHNICAL_SERVICES.contains(owner.getName()) && opensTransaction(method);
    }

    private static boolean isBackground(JavaMethod method) {
        return method.isAnnotatedWith(Scheduled.class)
                || method.isAnnotatedWith(Schedules.class)
                || method.isAnnotatedWith(ApplicationModuleListener.class);
    }

    private static boolean opensTransaction(JavaMethod method) {
        var attribute = TRANSACTIONS.getTransactionAttribute(
                method.reflect(), method.getOwner().reflect());
        return attribute != null && attribute.getPropagationBehavior() != TransactionDefinition.PROPAGATION_MANDATORY;
    }

    private static boolean isUseCaseClass(JavaClass type) {
        return type.getSimpleName().endsWith("UseCase");
    }

    private static boolean isApplicationService(JavaClass type) {
        return type.getName().startsWith(ROOT)
                && inPackage(type, "application")
                && !TECHNICAL_SERVICES.contains(type.getName())
                && (isUseCaseClass(type) || type.isMetaAnnotatedWith(Component.class));
    }

    private static boolean inPackage(JavaClass type, String segment) {
        return ("." + type.getPackageName() + ".").contains("." + segment + ".");
    }

    private static boolean isGenerated(JavaMethod method) {
        return method.getModifiers().contains(JavaModifier.SYNTHETIC)
                || method.getModifiers().contains(JavaModifier.BRIDGE);
    }

    private static long markers(JavaMethod method) {
        return MARKERS.stream().filter(method::isAnnotatedWith).count();
    }

    private static DescribedPredicate<JavaMethod> describe(String description, Predicate<JavaMethod> test) {
        return new DescribedPredicate<>(description) {
            @Override
            public boolean test(JavaMethod method) {
                return test.test(method);
            }
        };
    }

    private static ArchCondition<JavaMethod> satisfy(String description, Predicate<JavaMethod> test) {
        return new ArchCondition<>(description) {
            @Override
            public void check(JavaMethod method, ConditionEvents events) {
                if (!test.test(method)) {
                    events.add(SimpleConditionEvent.violated(method, method.getFullName() + " should " + description));
                }
            }
        };
    }

    private static ArchCondition<JavaClass> markInheritedPublicMethods() {
        return new ArchCondition<>("mark every public method a use case inherits") {
            @Override
            public void check(JavaClass item, ConditionEvents events) {
                if (!inPackage(item, "application") || !isUseCaseClass(item)) {
                    return;
                }
                item.getAllMethods().stream()
                        .filter(method -> !method.getOwner().equals(item))
                        .filter(method -> method.getOwner().getName().startsWith(ROOT))
                        .filter(method -> method.getModifiers().contains(JavaModifier.PUBLIC))
                        .filter(method -> !method.getModifiers().contains(JavaModifier.STATIC) && !isGenerated(method))
                        .filter(method -> markers(method) != 1)
                        .forEach(method -> events.add(SimpleConditionEvent.violated(
                                item, item.getName() + " inherits unmarked " + method.getFullName())));
            }
        };
    }

    private interface Forbidden {
        boolean test(JavaAccess<?> use, JavaMethod target);
    }

    // điều kiện báo vi phạm khi gặp lời gọi sai, nên dùng classes().should(...), không dùng noClasses()
    private static ArchCondition<JavaClass> notUse(
            String description, Predicate<JavaClass> origins, Forbidden forbidden) {
        return new ArchCondition<>("not " + description) {
            @Override
            public void check(JavaClass item, ConditionEvents events) {
                if (!origins.test(item)) {
                    return;
                }
                Stream.<JavaAccess<?>>concat(
                                item.getMethodCallsFromSelf().stream(), item.getMethodReferencesFromSelf().stream())
                        .forEach(use -> use.getTarget().resolveMember().ifPresent(member -> {
                            if (member instanceof JavaMethod target && forbidden.test(use, target)) {
                                events.add(SimpleConditionEvent.violated(use, use.getDescription()));
                            }
                        }));
            }
        };
    }
}
