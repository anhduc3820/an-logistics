package vn.anlogistics.tms.identity.infrastructure;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import org.casbin.jcasbin.main.SyncedEnforcer;
import org.casbin.jcasbin.model.Model;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;

/** Enforcer jCasbin với mô hình RBAC có miền ({@code authz/model.conf}); không dùng starter bên thứ ba (ADR-18). */
@Configuration(proxyBeanMethods = false)
class CasbinConfig {

    static SyncedEnforcer newEnforcer(CasbinPolicyAdapter adapter) {
        try {
            var model = new Model();
            model.loadModelFromText(
                    new ClassPathResource("authz/model.conf").getContentAsString(StandardCharsets.UTF_8));
            var enforcer = new SyncedEnforcer(model, adapter);
            enforcer.enableLog(false); // mặc định ghi mọi lần kiểm quyền, kèm mã người dùng
            enforcer.enableAutoSave(false);
            return enforcer;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Bean
    CasbinPolicyAdapter casbinPolicyAdapter() {
        return new CasbinPolicyAdapter();
    }

    @Bean
    SyncedEnforcer casbinEnforcer(CasbinPolicyAdapter adapter) {
        return newEnforcer(adapter);
    }

    @Bean
    PolicyReloader policyReloader(CasbinRuleStore store, CasbinPolicyAdapter adapter, SyncedEnforcer enforcer) {
        var reloader = new PolicyReloader(store, adapter, enforcer);
        reloader.reload(); // JdbcClient phụ thuộc Flyway nên bảng đã có
        return reloader;
    }
}
