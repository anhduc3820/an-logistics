package vn.anlogistics.tms.archfixture.application;

import org.springframework.transaction.annotation.Transactional;

/** Lớp mẫu cho UseCaseRulesTest: @Transactional trên lớp, phương thức không public. Không phải bean của ứng dụng. */
@Transactional
public class ClassLevelTransactional {
    void change() {}
}
