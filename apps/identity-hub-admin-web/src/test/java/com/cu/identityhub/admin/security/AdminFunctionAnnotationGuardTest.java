package com.cu.identityhub.admin.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 注解完整性守卫（无 DB）：管理端每个映射方法必须恰好标注一次功能操作，会话端点整类豁免。
 *
 * @author kewen
 * @since 2026-12-15
 */
class AdminFunctionAnnotationGuardTest {

    @Test
    void everyAdminEndpointIsAnnotatedOrWhitelisted() {
        List<AdminFunctionScan.ScannedEndpoint> endpoints = AdminFunctionScan.scan();
        assertThat(endpoints).isNotEmpty();

        List<String> failures = endpoints.stream()
                .filter(e -> !e.className().equals(AdminAuthController.class.getName()))
                .filter(e -> e.function() == null || e.function().isBlank()
                        || e.operation() == null || e.operation().isBlank())
                .map(e -> e.className() + "#" + e.methodName())
                .toList();

        assertThat(failures).as("未标注功能操作的管理端接口").isEmpty();
    }
}
