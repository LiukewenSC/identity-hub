package com.cu.identityhub.starter;

import com.cu.identityhub.admin.user.UserAdminController;
import com.cu.identityhub.core.id.SnowflakeIdGenerator;
import com.cu.identityhub.host.audit.AuditRecorder;
import com.cu.identityhub.host.crypto.AsymmetricEncryptionService;
import com.cu.identityhub.host.crypto.SymmetricEncryptionService;
import com.cu.identityhub.kernel.login.service.LoginService;
import com.cu.identityhub.test.support.MySqlTestSchema;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * starter 装配冒烟测试：断言核心与管理端 Bean 同进程加载且无重复注册。
 *
 * @author kewen
 * @since 2026-12-11
 */
@SpringBootTest
class IdentityHubStarterContextTest {

    /** 独立测试 schema，避免依赖本机 identity_hub。 */
    private static final MySqlTestSchema SCHEMA = MySqlTestSchema.create();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", SCHEMA::jdbcUrl);
        registry.add("spring.datasource.username", SCHEMA::username);
        registry.add("spring.datasource.password", SCHEMA::password);
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "1");
    }

    @AfterAll
    static void dropSchema() {
        SCHEMA.close();
    }

    /** Spring 应用上下文。 */
    @Autowired
    private ApplicationContext applicationContext;

    @Test
    void coreAndAdminBeansArePresentInSingleContext() {
        assertThat(applicationContext.getBean(LoginService.class)).isNotNull();
        assertThat(applicationContext.getBean(UserAdminController.class)).isNotNull();
    }

    @Test
    void exactlyOneSharedSnowflakeGeneratorIsPresent() {
        assertThat(applicationContext.getBeansOfType(SnowflakeIdGenerator.class)).hasSize(1);
        assertThat(applicationContext.getBean(AuditRecorder.class)).isNotNull();
    }

    @Test
    void authorizeAndAdminEndpointsAreMapped() {
        RequestMappingHandlerMapping handlerMapping = applicationContext.getBean(
                "requestMappingHandlerMapping", RequestMappingHandlerMapping.class);
        var paths = handlerMapping.getHandlerMethods().keySet().stream()
                .flatMap(info -> info.getPathPatternsCondition() == null
                        ? java.util.stream.Stream.<String>empty()
                        : info.getPathPatternsCondition().getPatterns().stream()
                                .map(Object::toString))
                .toList();
        assertThat(paths).contains("/application/{applicationPluginId}/authorize");
        assertThat(paths).anyMatch(path -> path.startsWith("/api/admin/v1"));
    }

    @Test
    void unifiedCryptoBeansLoadFromApplicationYml() {
        SymmetricEncryptionService symmetric = applicationContext.getBean(SymmetricEncryptionService.class);
        assertThat(applicationContext.getBean(AsymmetricEncryptionService.class)).isNotNull();
        String ciphertext = symmetric.encryptText("dictionary", "application-yml-smoke");
        assertThat(ciphertext).startsWith("ihc1.AES_256_GCM.dictionary.dict-v1.");
        assertThat(symmetric.decryptText("dictionary", ciphertext)).isEqualTo("application-yml-smoke");
    }
}
