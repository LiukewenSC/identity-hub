package com.cu.sso.plugin.password;

import com.cu.sso.plugin.core.host.PasswordValidateResult;
import com.cu.sso.plugin.core.host.PasswordValidationService;
import com.cu.sso.plugin.core.model.AuthRequest;
import com.cu.sso.plugin.core.model.AuthResult;
import com.cu.sso.plugin.core.model.AuthenticationPluginInstanceView;
import com.cu.sso.plugin.core.model.AuthTraceView;
import com.cu.sso.plugin.core.model.AuthType;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 验证密码插件只做凭据委托：交互类型为 INLINE，失败转述宿主给出的错误码。
 *
 * @author kewen
 * @since 2026-12-05
 */
class PasswordPluginTest {

    private final PasswordValidationService validationService = mock(PasswordValidationService.class);
    private final PasswordPlugin plugin = new PasswordPlugin(validationService);

    @Test
    void delegatesCredentialValidationToHostService() {
        when(validationService.validatePassword("admin", "admin123"))
                .thenReturn(PasswordValidateResult.success("usr_admin_001", "admin", "Administrator"));

        AuthResult result = plugin.authenticate(request("admin", "admin123"), traceView());

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getUsername()).isEqualTo("admin");
        assertThat(result.getUserUuid()).isEqualTo("usr_admin_001");
        assertThat(result.getDisplayName()).isEqualTo("Administrator");
        // 认证轨迹的标识由宿主回填，插件不再回显。
        assertThat(result.getTraceId()).isNull();
    }

    @Test
    void relaysHostFailureCodeWithoutInventingOne() {
        when(validationService.validatePassword("admin", "wrong"))
                .thenReturn(PasswordValidateResult.failure("USER_ERROR_PASSWORD"));

        AuthResult result = plugin.authenticate(request("admin", "wrong"), traceView());

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getErrorCode()).isEqualTo("USER_ERROR_PASSWORD");
    }

    @Test
    void exposesInlineEntryPoint() {
        assertThat(plugin.authenticationPluginId()).isEqualTo("system_plugin_password");
        assertThat(plugin.authType()).isEqualTo(AuthType.INLINE);
        assertThat(plugin.supportFirstAuth()).isTrue();
        assertThat(plugin.supportSecondAuth()).isFalse();
        assertThat(plugin.buildAuthUrl(instanceView(), "trace-1", null)).isEqualTo(
                "/frontend/login/#/password?traceId=trace-1&authenticationPluginInstanceId=password");
    }

    private AuthenticationPluginInstanceView instanceView() {
        return new AuthenticationPluginInstanceView("password", "system_plugin_password", "Password Login", null);
    }

    private AuthRequest request(String username, String password) {
        return new AuthRequest("trace-1", instanceView(), username, password, "demo_app");
    }

    private AuthTraceView traceView() {
        return new AuthTraceView("trace-1", "login-1", "password", "auth_uuid_password",
                null, 0L, Long.MAX_VALUE);
    }
}
