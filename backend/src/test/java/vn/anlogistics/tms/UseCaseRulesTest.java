package vn.anlogistics.tms;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import vn.anlogistics.tms.archfixture.application.CallsBackgroundDirectly;
import vn.anlogistics.tms.archfixture.application.ClassLevelTransactional;
import vn.anlogistics.tms.archfixture.application.EmptyPermissionUseCase;
import vn.anlogistics.tms.archfixture.application.FinalClassUseCase;
import vn.anlogistics.tms.archfixture.application.FinalMarkedUseCase;
import vn.anlogistics.tms.archfixture.application.GoodUseCase;
import vn.anlogistics.tms.archfixture.application.InheritedTransactional;
import vn.anlogistics.tms.archfixture.application.InheritsUnmarkedUseCase;
import vn.anlogistics.tms.archfixture.application.JakartaTransactional;
import vn.anlogistics.tms.archfixture.application.ListenerNotSystemOnly;
import vn.anlogistics.tms.archfixture.application.MarkedInterfaceUseCase;
import vn.anlogistics.tms.archfixture.application.NoMarkerUseCase;
import vn.anlogistics.tms.archfixture.application.PlainService;
import vn.anlogistics.tms.archfixture.application.PrivateMarkedUseCase;
import vn.anlogistics.tms.archfixture.application.ScheduledNotSystemOnly;
import vn.anlogistics.tms.archfixture.application.SelfCallingUseCase;
import vn.anlogistics.tms.archfixture.application.StaticMarkedUseCase;
import vn.anlogistics.tms.archfixture.application.TransactionalBase;
import vn.anlogistics.tms.archfixture.application.TransactionalWithoutMarker;
import vn.anlogistics.tms.archfixture.application.TwoMarkersUseCase;
import vn.anlogistics.tms.archfixture.application.UnmarkedBase;
import vn.anlogistics.tms.archfixture.web.CallsMarkedUseCase;
import vn.anlogistics.tms.archfixture.web.CallsSystemOnly;
import vn.anlogistics.tms.archfixture.web.CallsUnmarkedService;
import vn.anlogistics.tms.archfixture.web.DeclaresWrongUseCase;
import vn.anlogistics.tms.archfixture.web.UnvalidatedBody;
import vn.anlogistics.tms.archfixture.web.UsesJdbc;

/** Chứng minh luật đánh dấu quyền làm build lỗi khi vi phạm (tiêu chí ra phase P02). */
class UseCaseRulesTest {

    /** Lớp đầu tiên là lớp vi phạm; các lớp sau chỉ cần để ArchUnit thấy quan hệ. */
    private static Arguments violation(ArchRule rule, Class<?>... fixtures) {
        return Arguments.of(fixtures[0].getSimpleName(), rule, fixtures);
    }

    static Stream<Arguments> violations() {
        return Stream.of(
                violation(UseCaseRules.useCasesHaveExactlyOneMarker, NoMarkerUseCase.class),
                violation(UseCaseRules.useCasesHaveExactlyOneMarker, TwoMarkersUseCase.class),
                violation(UseCaseRules.useCasesHaveExactlyOneMarker, TransactionalWithoutMarker.class),
                violation(UseCaseRules.useCasesHaveExactlyOneMarker, ClassLevelTransactional.class),
                violation(UseCaseRules.useCasesHaveExactlyOneMarker, JakartaTransactional.class),
                violation(
                        UseCaseRules.useCasesHaveExactlyOneMarker,
                        InheritedTransactional.class,
                        TransactionalBase.class),
                violation(
                        UseCaseRules.inheritedUseCaseMethodsAreMarked,
                        InheritsUnmarkedUseCase.class,
                        UnmarkedBase.class),
                violation(UseCaseRules.backgroundMethodsAreSystemOnly, ScheduledNotSystemOnly.class),
                violation(UseCaseRules.backgroundMethodsAreSystemOnly, ListenerNotSystemOnly.class),
                violation(UseCaseRules.requiresPermissionNamesAPermission, EmptyPermissionUseCase.class),
                violation(UseCaseRules.markedMethodsAreProxyable, PrivateMarkedUseCase.class),
                violation(UseCaseRules.markedMethodsAreProxyable, StaticMarkedUseCase.class),
                violation(UseCaseRules.markedMethodsAreProxyable, FinalMarkedUseCase.class),
                violation(UseCaseRules.markedMethodsAreProxyable, FinalClassUseCase.class),
                violation(UseCaseRules.markedMethodsAreProxyable, MarkedInterfaceUseCase.class),
                violation(UseCaseRules.markedMethodsAreNeverCalledFromTheirOwnClass, SelfCallingUseCase.class),
                violation(
                        UseCaseRules.backgroundMethodsAreNeverCalledDirectly,
                        CallsBackgroundDirectly.class,
                        GoodUseCase.class),
                violation(UseCaseRules.webNeverCallsSystemOnly, CallsSystemOnly.class, GoodUseCase.class),
                violation(UseCaseRules.webCallsOnlyMarkedUseCases, CallsUnmarkedService.class, PlainService.class),
                violation(UseCaseRules.webStaysOutOfPersistence, UsesJdbc.class),
                violation(UseCaseRules.requestBodiesAreValidated, UnvalidatedBody.class));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("violations")
    void ruleRejectsViolation(String name, ArchRule rule, Class<?>[] fixtures) {
        JavaClasses classes = new ClassFileImporter().importClasses(fixtures);
        assertThatThrownBy(() -> rule.check(classes))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining(name);
    }

    @Test
    void endpointDeclaringAnotherUseCaseIsRejected() {
        var classes = new ClassFileImporter().importClasses(DeclaresWrongUseCase.class, GoodUseCase.class);
        assertThatThrownBy(() -> UseCaseRules.endpointCallsItsDeclaredUseCase.check(classes))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("DeclaresWrongUseCase");
    }

    @Test
    void everyRuleAcceptsAGoodUseCase() {
        var classes = new ClassFileImporter().importClasses(GoodUseCase.class, CallsMarkedUseCase.class);
        Stream.of(
                        UseCaseRules.useCasesHaveExactlyOneMarker,
                        UseCaseRules.inheritedUseCaseMethodsAreMarked,
                        UseCaseRules.backgroundMethodsAreSystemOnly,
                        UseCaseRules.requiresPermissionNamesAPermission,
                        UseCaseRules.markedMethodsAreProxyable,
                        UseCaseRules.markedMethodsAreNeverCalledFromTheirOwnClass,
                        UseCaseRules.backgroundMethodsAreNeverCalledDirectly,
                        UseCaseRules.webNeverCallsSystemOnly,
                        UseCaseRules.webCallsOnlyMarkedUseCases,
                        UseCaseRules.webStaysOutOfPersistence)
                .forEach(rule -> rule.check(classes));
    }
}
