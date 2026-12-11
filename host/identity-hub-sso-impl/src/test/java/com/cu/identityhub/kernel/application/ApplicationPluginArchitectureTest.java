package com.cu.identityhub.kernel.application;

import com.cu.identityhub.kernel.application.service.ApplicationAuthorizationService;

import com.cu.identityhub.kernel.login.service.LoginServiceImpl;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证主模块登录编排不依赖具体应用插件实现类型。
 */
class ApplicationPluginArchitectureTest {

    @Test
    void loginServiceDoesNotDependOnApplicationImplementationTypes() {
        assertNoImplementationDependency(LoginServiceImpl.class, ".oauth2");
        assertNoImplementationDependency(LoginServiceImpl.class, ".oidc");
        assertNoImplementationDependency(LoginServiceImpl.class, ".saml");
    }

    @Test
    void applicationAuthorizationServiceDoesNotDependOnImplementationTypes() {
        assertNoImplementationDependency(ApplicationAuthorizationService.class, ".oauth2");
        assertNoImplementationDependency(ApplicationAuthorizationService.class, ".oidc");
        assertNoImplementationDependency(ApplicationAuthorizationService.class, ".saml");
    }

    private void assertNoImplementationDependency(Class<?> type, String packageFragment) {
        for (Field field : type.getDeclaredFields()) {
            assertThat(field.getType().getName()).doesNotContain(packageFragment);
        }
        for (Method method : type.getDeclaredMethods()) {
            assertThat(method.getReturnType().getName()).doesNotContain(packageFragment);
            for (Class<?> parameterType : method.getParameterTypes()) {
                assertThat(parameterType.getName()).doesNotContain(packageFragment);
            }
        }
    }
}
