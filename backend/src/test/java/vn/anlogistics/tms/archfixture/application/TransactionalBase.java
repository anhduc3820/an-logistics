package vn.anlogistics.tms.archfixture.application;

import org.springframework.transaction.annotation.Transactional;

/** Lớp mẫu cho UseCaseRulesTest: lớp cha mở giao dịch. Không phải bean của ứng dụng. */
@Transactional
public abstract class TransactionalBase {}
