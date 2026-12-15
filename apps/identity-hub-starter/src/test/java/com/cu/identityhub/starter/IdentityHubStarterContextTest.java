package com.cu.identityhub.starter;

import com.cu.identityhub.admin.user.UserAdminController;
import com.cu.identityhub.core.id.SnowflakeIdGenerator;
import com.cu.identityhub.host.audit.AuditRecorder;
import com.cu.identityhub.kernel.login.service.LoginService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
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
}
