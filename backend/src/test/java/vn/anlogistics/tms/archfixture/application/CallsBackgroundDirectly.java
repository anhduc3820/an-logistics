package vn.anlogistics.tms.archfixture.application;

/** Lớp mẫu cho UseCaseRulesTest: gọi tay việc nền qua method reference. Không phải bean của ứng dụng. */
public class CallsBackgroundDirectly {
    public Runnable job(GoodUseCase useCase) {
        return useCase::tick;
    }
}
