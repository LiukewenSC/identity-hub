package com.cu.identityhub.kernel.login.service;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证登录主流程不依赖 OIDC 具体实现类型。
 *
 * @author kewen
 * @since 2026-12-05
 */
class LoginServiceArchitectureTest {

    @Test
    void loginServiceDoesNotDependOnOidcImplementationTypes() {
        assertNoPluginImplementationDependency(".oidc");
    }

    @Test
    void loginServiceDoesNotDependOnSamlImplementationTypes() {
        assertNoPluginImplementationDependency(".saml");
    }

    private void assertNoPluginImplementationDependency(String packageFragment) {
        for (Field field : LoginServiceImpl.class.getDeclaredFields()) {
            assertThat(field.getType().getName()).doesNotContain(packageFragment);
        }
        for (Method method : LoginServiceImpl.class.getDeclaredMethods()) {
            assertThat(method.getReturnType().getName()).doesNotContain(packageFragment);
            for (Class<?> parameterType : method.getParameterTypes()) {
                assertThat(parameterType.getName()).doesNotContain(packageFragment);
            }
        }
    }
}
