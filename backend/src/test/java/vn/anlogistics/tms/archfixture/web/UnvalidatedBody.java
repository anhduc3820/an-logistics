package vn.anlogistics.tms.archfixture.web;

import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.RequestBody;

/** Lớp mẫu cho UseCaseRulesTest: thân yêu cầu có ràng buộc nhưng thiếu {@code @Valid}. Không phải bean của ứng dụng. */
public class UnvalidatedBody {
    public record Body(@NotNull Long version) {}

    public void handle(@RequestBody Body body) {}
}
