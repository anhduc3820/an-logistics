package vn.anlogistics.tms.archfixture.application;

import jakarta.transaction.Transactional;

/** Lớp mẫu cho UseCaseRulesTest: giao dịch Jakarta không đánh dấu. Không phải bean của ứng dụng. */
public class JakartaTransactional {
    @Transactional
    public void change() {}
}
