package com.cu.identityhub.admin.application;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证应用管理服务不依赖 OAuth2/OIDC 等具体应用插件实现类型。
 */
class ApplicationPluginInstanceAdminArchitectureTest {

    @Test
    void adminServiceDoesNotDependOnApplicationPluginImplementations() {
        assertNoImplementationDependency(ApplicationPluginInstanceAdminService.class, ".oauth2");
        assertNoImplementationDependency(ApplicationPluginInstanceAdminService.class, ".oidc");
    }

    @Test
    void adminControllerDoesNotDependOnApplicationPluginImplementations() {
        assertNoImplementationDependency(ApplicationPluginInstanceAdminController.class, ".oauth2");
        assertNoImplementationDependency(ApplicationPluginInstanceAdminController.class, ".oidc");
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
