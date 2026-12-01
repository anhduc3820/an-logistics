package vn.anlogistics.tms.archfixture.application;

import org.springframework.transaction.annotation.Transactional;

/** Lớp mẫu cho UseCaseRulesTest: mở giao dịch mà không đánh dấu. Không phải bean. */
public class TransactionalWithoutMarker {

    @Transactional
    public void change() {}
}
