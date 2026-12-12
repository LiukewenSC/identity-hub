package com.cu.identityhub.plugin.authentication.core;

import com.cu.identityhub.plugin.authentication.core.host.PluginBootstrap;
import com.cu.identityhub.plugin.authentication.core.model.AuthenticationPluginInstanceView;
import com.cu.identityhub.plugin.authentication.core.model.AuthTraceView;
import com.cu.identityhub.plugin.authentication.core.model.AuthenticatedPrincipal;
import com.cu.identityhub.plugin.authentication.core.model.SendVerificationCodeRequest;
import com.cu.identityhub.plugin.authentication.core.model.VerifyVerificationCodeRequest;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
    void traceViewExposesOnlyExpectedIdentityBeyondTraceFields() {
        // expectedUserId 是宿主为第二步声明的待校验身份，不是认证结果：
        // 允许它进入视图是为了让发码能按预期账号绑地址；
        // 结果类字段（userId/username/displayName/openId/authSuccess/status）仍必须缺席，
        // 有任何一个混入都会给插件绕过宿主回填校验的通道。
        assertEquals(Set.of("traceId", "loginStateId", "authenticationPluginInstanceId",
                "redirectUri", "createdAt", "expiresAt", "expectedUserId"), accessorNames(AuthTraceView.class));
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
    void sendVerificationCodeRequestCarriesOnlyDestination() {
        AuthenticationPluginInstanceView instance = new AuthenticationPluginInstanceView(
                "email-code", "system_plugin_email_code", "Email Login", "{}");
        SendVerificationCodeRequest request = new SendVerificationCodeRequest(instance, "user@example.com");

        assertEquals(Set.of("authenticationPluginInstanceView", "destination"),
                accessorNames(SendVerificationCodeRequest.class));
        assertEquals(instance, request.authenticationPluginInstanceView());
        assertEquals("user@example.com", request.destination());
        assertReadonly(SendVerificationCodeRequest.class);
    }

    @Test
    void verifyVerificationCodeRequestRequiresCode() {
        AuthenticationPluginInstanceView instance = new AuthenticationPluginInstanceView(
                "email-code", "system_plugin_email_code", "Email Login", "{}");
        VerifyVerificationCodeRequest request =
                new VerifyVerificationCodeRequest(instance, "user@example.com", "123456");

        assertEquals(Set.of("authenticationPluginInstanceView", "destination", "code"),
                accessorNames(VerifyVerificationCodeRequest.class));
        assertEquals(instance, request.authenticationPluginInstanceView());
        assertEquals("user@example.com", request.destination());
        assertEquals("123456", request.code());
        assertReadonly(VerifyVerificationCodeRequest.class);
        org.junit.jupiter.api.Assertions.assertThrows(NullPointerException.class,
                () -> new VerifyVerificationCodeRequest(instance, "user@example.com", null));
    }

    /** 视图不得有 setter：插件改动作废后仍以为已落库，是最难排查的一类缺陷。 */
    private void assertReadonly(Class<?> type) {
        assertTrue(Arrays.stream(type.getDeclaredMethods())
                        .noneMatch(method -> method.getName().startsWith("set")),
                () -> type.getSimpleName() + " 不应暴露 setter");
    }

    /** 取值属性名集合（record 组件或 getter 均可），用于钉住跨边界字段清单。 */
    private Set<String> accessorNames(Class<?> type) {
        java.util.HashSet<String> names = new java.util.HashSet<>();
        if (type.isRecord()) {
            Arrays.stream(type.getRecordComponents())
                    .forEach(component -> names.add(component.getName()));
        }
        declaredNames(type).stream()
                .filter(name -> name.startsWith("get") && name.length() > 3)
                .map(name -> Character.toLowerCase(name.charAt(3)) + name.substring(4))
                .forEach(names::add);
        return names;
    }

    private Set<String> declaredNames(Class<?> type) {
        return Arrays.stream(type.getDeclaredMethods())
                .map(Method::getName)
                .collect(Collectors.toSet());
    }
}
