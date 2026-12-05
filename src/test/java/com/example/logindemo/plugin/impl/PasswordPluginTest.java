package com.example.logindemo.plugin.impl;

import com.example.logindemo.model.AuthTrace;
import com.example.logindemo.model.EnterpriseAuth;
import com.example.logindemo.model.TraceStatus;
import com.example.logindemo.plugin.AuthRequest;
import com.example.logindemo.plugin.AuthResult;
import com.example.logindemo.plugin.PasswordValidateResult;
import com.example.logindemo.plugin.PasswordValidationService;
import com.example.logindemo.repository.AuthTraceRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证密码插件的 trace 归属校验与 open_id 空值兼容。
 *
 * @author kewen
 * @since 2026-12-05
 */
class PasswordPluginTest {

    @Test
    void passesNullOpenIdForPasswordAuthentication() {
        PasswordValidationService validationService = mock(PasswordValidationService.class);
        AuthTraceRepository traceRepository = mock(AuthTraceRepository.class);
        PasswordPlugin plugin = new PasswordPlugin(validationService, traceRepository);
        when(validationService.validatePassword("admin", "admin123"))
                .thenReturn(PasswordValidateResult.success("usr_admin_001", "admin", "Administrator"));
        when(traceRepository.findById("trace-1")).thenReturn(Optional.of(pendingTrace()));
        when(traceRepository.updateAuthResult(
                "trace-1", "admin", "usr_admin_001", "Administrator", null, true)).thenReturn(1);

        AuthResult result = plugin.authenticate(new AuthRequest(
                "trace-1", passwordAuth(), "admin", "admin123", "demo_app"));

        assertThat(result.isSuccess()).isTrue();
        verify(traceRepository).updateAuthResult(
                "trace-1", "admin", "usr_admin_001", "Administrator", null, true);
    }

    @Test
    void rejectsTraceFromAnotherPlugin() {
        PasswordValidationService validationService = mock(PasswordValidationService.class);
        AuthTraceRepository traceRepository = mock(AuthTraceRepository.class);
        PasswordPlugin plugin = new PasswordPlugin(validationService, traceRepository);
        AuthTrace trace = pendingTrace();
        trace.setAuthenticationPluginId("system_plugin_oidc");
        when(traceRepository.findById("trace-1")).thenReturn(Optional.of(trace));

        AuthResult result = plugin.authenticate(new AuthRequest(
                "trace-1", passwordAuth(), "admin", "admin123", "demo_app"));

        assertThat(result.isSuccess()).isFalse();
        org.mockito.Mockito.verifyNoInteractions(validationService);
    }

    private AuthTrace pendingTrace() {
        AuthTrace trace = new AuthTrace();
        trace.setTraceId("trace-1");
        trace.setAuthenticationPluginId("system_plugin_password");
        trace.setEnterpriseAuthId("password");
        trace.setStatus(TraceStatus.PENDING);
        return trace;
    }

    private EnterpriseAuth passwordAuth() {
        EnterpriseAuth auth = new EnterpriseAuth();
        auth.setEnterpriseAuthUuid("auth_uuid_password");
        auth.setEnterpriseAuthId("password");
        auth.setAuthenticationPluginId("system_plugin_password");
        return auth;
    }
}
