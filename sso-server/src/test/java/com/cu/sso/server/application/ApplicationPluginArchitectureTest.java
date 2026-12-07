package com.cu.sso.server.application;

import com.cu.sso.server.service.impl.LoginServiceImpl;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证主模块登录编排不依赖具体应用插件实现类型。
 */
class ApplicationPluginArchitectureTest {

    @Test
    void loginServiceDoesNotDependOnOAuth2OrOidcImplementationTypes() {
        assertNoImplementationDependency(LoginServiceImpl.class, ".oauth2");
        assertNoImplementationDependency(LoginServiceImpl.class, ".oidc");
    }

    @Test
    void applicationAuthorizationServiceDoesNotDependOnImplementationTypes() {
        assertNoImplementationDependency(ApplicationAuthorizationService.class, ".oauth2");
        assertNoImplementationDependency(ApplicationAuthorizationService.class, ".oidc");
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
