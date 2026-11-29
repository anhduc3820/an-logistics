package vn.anlogistics.tms.shared;

import java.util.UUID;

/**
 * Sinh mã hiển thị {@code DH-yyMM-nnnnn}, {@code CX-yyMM-nnnnn}, duy nhất theo công ty, đếm lại theo tháng giờ Việt Nam
 * (ADR-14, tab 3 § Quy ước). Phải gọi trong giao dịch của use case.
 */
public interface CodeGenerator {

    String next(UUID companyId, CodePrefix prefix);
}
