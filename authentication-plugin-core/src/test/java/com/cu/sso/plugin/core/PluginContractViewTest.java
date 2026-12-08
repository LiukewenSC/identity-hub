package com.cu.sso.plugin.core;

import com.cu.sso.plugin.core.host.PluginBootstrap;
import com.cu.sso.plugin.core.model.AuthenticationPluginInstanceView;
import com.cu.sso.plugin.core.model.AuthTraceView;
import com.cu.sso.plugin.core.model.AuthenticatedPrincipal;
import com.cu.sso.plugin.core.model.VerificationCodeRequest;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证跨边界视图只暴露插件确实需要的字段：轨迹状态与身份回填、实例的本地映射字段
 * 一旦出现，插件就有读取上一条身份或绕过宿主校验的通道。
 *
 * @author kewen
 * @since 2026-12-06
 */
class PluginContractViewTest {

    @Test
    void traceViewExposesNoStatusOrIdentityFields() {
        assertEquals(Set.of("traceId", "loginStateId", "authenticationPluginInstanceId", "authenticationPluginInstanceUuid",
                "redirectUri", "createdAt", "expiresAt"), accessorNames(AuthTraceView.class));
        assertReadonly(AuthTraceView.class);
    }

    @Test
    void instanceViewExposesNoHostOnlyFields() {
        assertEquals(Set.of("authenticationPluginInstanceId", "authenticationPluginId", "name", "attributes"),
                accessorNames(AuthenticationPluginInstanceView.class));
        assertReadonly(AuthenticationPluginInstanceView.class);
    }

    @Test
    void principalCarriesIdentityOnly() {
        assertEquals(Set.of("userId", "employeeNo", "username", "displayName"),
                accessorNames(AuthenticatedPrincipal.class));
        assertReadonly(AuthenticatedPrincipal.class);
    }

    @Test
    void bootstrapDeliversHostRuntimeHandles() {
        assertTrue(declaredNames(PluginBootstrap.class).containsAll(
                List.of("dataSource", "traceTtlSeconds", "setting", "cacheFor")));
    }

    @Test
    void verificationCodeRequestCarriesOnlyChallengeInputs() {
        AuthenticationPluginInstanceView instance = new AuthenticationPluginInstanceView(
                "email-code", "system_plugin_email_code", "Email Login", "{}");
        VerificationCodeRequest request = new VerificationCodeRequest(instance, "user@example.com", null);

        assertEquals(Set.of("authenticationPluginInstanceView", "destination", "code"),
                accessorNames(VerificationCodeRequest.class));
        assertEquals(instance, request.getAuthenticationPluginInstanceView());
        assertEquals("user@example.com", request.getDestination());
        assertNull(request.getCode());
        assertReadonly(VerificationCodeRequest.class);
    }

    /** 视图不得有 setter：插件改动作废后仍以为已落库，是最难排查的一类缺陷。 */
    private void assertReadonly(Class<?> type) {
        assertTrue(Arrays.stream(type.getDeclaredMethods())
                        .noneMatch(method -> method.getName().startsWith("set")),
                () -> type.getSimpleName() + " 不应暴露 setter");
    }

    /** 取值方法对应的属性名集合，用于钉住跨边界字段清单。 */
    private Set<String> accessorNames(Class<?> type) {
        return declaredNames(type).stream()
                .filter(name -> name.startsWith("get"))
                .map(name -> Character.toLowerCase(name.charAt(3)) + name.substring(4))
                .collect(Collectors.toSet());
    }

    private Set<String> declaredNames(Class<?> type) {
        return Arrays.stream(type.getDeclaredMethods())
                .map(Method::getName)
                .collect(Collectors.toSet());
    }
}
