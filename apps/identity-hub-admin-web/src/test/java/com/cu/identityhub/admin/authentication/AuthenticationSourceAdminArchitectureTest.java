package com.cu.identityhub.admin.authentication;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证管理服务不依赖 OIDC/SAML 等插件实现类型，保持插件无关。
 */
class AuthenticationSourceAdminArchitectureTest {

    @Test
    void adminServiceDoesNotDependOnPluginImplementationTypes() {
        for (Field field : AuthenticationSourceAdminService.class.getDeclaredFields()) {
            assertThat(field.getType().getName()).doesNotContain(".oidc");
            assertThat(field.getType().getName()).doesNotContain(".saml");
        }
        for (Method method : AuthenticationSourceAdminService.class.getDeclaredMethods()) {
            assertThat(method.getReturnType().getName()).doesNotContain(".oidc");
            assertThat(method.getReturnType().getName()).doesNotContain(".saml");
            for (Class<?> parameterType : method.getParameterTypes()) {
                assertThat(parameterType.getName()).doesNotContain(".oidc");
                assertThat(parameterType.getName()).doesNotContain(".saml");
            }
        }
    }
}
