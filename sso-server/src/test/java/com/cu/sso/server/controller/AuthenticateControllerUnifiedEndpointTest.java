package com.cu.sso.server.controller;

import com.cu.sso.plugin.core.AuthenticationPlugin;
import com.cu.sso.plugin.core.InlineAuthenticationPlugin;
import com.cu.sso.plugin.core.PluginRegistry;
import com.cu.sso.plugin.core.VerificationCodeAuthenticationPlugin;
import com.cu.sso.plugin.core.model.AuthCredentialRequest;
import com.cu.sso.plugin.core.model.AuthResult;
import com.cu.sso.plugin.core.model.AuthenticationPluginException;
import com.cu.sso.plugin.core.model.PluginErrorCode;
import com.cu.sso.server.model.AuthTrace;
import com.cu.sso.server.model.AuthenticationPluginInstance;
import com.cu.sso.server.model.TraceStatus;
import com.cu.sso.server.repository.AuthTraceRepository;
import com.cu.sso.server.repository.AuthenticationPluginInstanceRepository;
import com.cu.sso.server.service.impl.AuthenticationCompletionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证统一凭据提交端点：密码/验证码成功、插件侧凭据拒绝、插件类型不匹配与轨迹失效。
 *
 * @author kewen
 * @since 2026-12-07
 */
class AuthenticateControllerUnifiedEndpointTest {

    private AuthenticationPluginInstanceRepository instanceRepository;
    private PluginRegistry pluginRegistry;
    private AuthTraceRepository traceRepository;
    private InlineAuthenticationPlugin passwordPlugin;
    private VerificationCodeAuthenticationPlugin codePlugin;
    private AuthenticationPlugin unsupportedPlugin;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        instanceRepository = mock(AuthenticationPluginInstanceRepository.class);
        pluginRegistry = mock(PluginRegistry.class);
        traceRepository = mock(AuthTraceRepository.class);
        passwordPlugin = mock(InlineAuthenticationPlugin.class);
        codePlugin = mock(VerificationCodeAuthenticationPlugin.class);
        unsupportedPlugin = mock(AuthenticationPlugin.class);

        when(instanceRepository.findByAuthenticationPluginInstanceId("password"))
                .thenReturn(Optional.of(instance("password", "system_plugin_password", "auth_uuid_password")));
        when(instanceRepository.findByAuthenticationPluginInstanceId("email-code"))
                .thenReturn(Optional.of(instance("email-code", "system_plugin_email_code", "auth_uuid_email_code")));
        when(instanceRepository.findByAuthenticationPluginInstanceId("saml"))
                .thenReturn(Optional.of(instance("saml", "system_plugin_saml", "auth_uuid_saml")));

        when(pluginRegistry.findByAuthenticationPluginId("system_plugin_password"))
                .thenReturn(Optional.of(passwordPlugin));
        when(pluginRegistry.findByAuthenticationPluginId("system_plugin_email_code"))
                .thenReturn(Optional.of(codePlugin));
        when(pluginRegistry.findByAuthenticationPluginId("system_plugin_saml"))
                .thenReturn(Optional.of(unsupportedPlugin));

        when(passwordPlugin.authenticationPluginId()).thenReturn("system_plugin_password");
        when(codePlugin.authenticationPluginId()).thenReturn("system_plugin_email_code");
        when(unsupportedPlugin.authenticationPluginId()).thenReturn("system_plugin_saml");

        mockMvc = MockMvcBuilders.standaloneSetup(new AuthenticateController(
                        pluginRegistry, instanceRepository,
                        new AuthenticationCompletionService(traceRepository)))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void authenticatesPasswordCredential() throws Exception {
        stubPasswordSuccess();

        mockMvc.perform(post("/api/bff/v2.0/public/authenticate/password/authenticate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"traceId":"trace-1","credential":{
                                  "type":"password","values":{"username":"admin","password":"admin123"}}}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.username").value("admin"))
                .andExpect(jsonPath("$.data.traceId").value("trace-1"));

        verify(passwordPlugin).authenticate(any(AuthCredentialRequest.class), any());
    }

    @Test
    void authenticatesVerificationCodeCredential() throws Exception {
        stubVerificationCodeSuccess();

        mockMvc.perform(post("/api/bff/v2.0/public/authenticate/email-code/authenticate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"traceId":"trace-1","credential":{
                                  "type":"verification_code",
                                  "values":{"destination":"user@example.com","code":"123456"}}}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.username").value("admin"))
                .andExpect(jsonPath("$.data.traceId").value("trace-1"));

        verify(codePlugin).authenticate(any(AuthCredentialRequest.class), any());
    }

    @Test
    void rejectsVerificationCodeCredentialForPasswordPlugin() throws Exception {
        when(traceRepository.findById("trace-1")).thenReturn(Optional.of(passwordTrace()));
        stubCredentialFailure(passwordPlugin);

        mockMvc.perform(post("/api/bff/v2.0/public/authenticate/password/authenticate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"traceId":"trace-1","credential":{
                                  "type":"verification_code",
                                  "values":{"destination":"user@example.com","code":"123456"}}}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIAL"));
    }

    @Test
    void rejectsPasswordCredentialForVerificationCodePlugin() throws Exception {
        when(traceRepository.findById("trace-1")).thenReturn(Optional.of(emailTrace()));
        stubCredentialFailure(codePlugin);

        mockMvc.perform(post("/api/bff/v2.0/public/authenticate/email-code/authenticate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"traceId":"trace-1","credential":{
                                  "type":"password","values":{"username":"admin","password":"admin123"}}}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIAL"));
    }

    @Test
    void rejectsMissingCredential() throws Exception {
        when(traceRepository.findById("trace-1")).thenReturn(Optional.of(passwordTrace()));
        stubCredentialFailure(passwordPlugin);

        mockMvc.perform(post("/api/bff/v2.0/public/authenticate/password/authenticate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"traceId":"trace-1"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIAL"));
    }

    @Test
    void rejectsUnknownCredentialType() throws Exception {
        when(traceRepository.findById("trace-1")).thenReturn(Optional.of(passwordTrace()));
        stubCredentialFailure(passwordPlugin);

        mockMvc.perform(post("/api/bff/v2.0/public/authenticate/password/authenticate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"traceId":"trace-1","credential":{
                                  "type":"totp","values":{"code":"123456"}}}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIAL"));
    }

    @Test
    void rejectsMissingPasswordFields() throws Exception {
        when(traceRepository.findById("trace-1")).thenReturn(Optional.of(passwordTrace()));
        stubCredentialFailure(passwordPlugin);

        mockMvc.perform(post("/api/bff/v2.0/public/authenticate/password/authenticate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"traceId":"trace-1","credential":{
                                  "type":"password","values":{"username":"admin"}}}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIAL"));
    }

    @Test
    void rejectsMissingVerificationCodeFields() throws Exception {
        when(traceRepository.findById("trace-1")).thenReturn(Optional.of(emailTrace()));
        stubCredentialFailure(codePlugin);

        mockMvc.perform(post("/api/bff/v2.0/public/authenticate/email-code/authenticate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"traceId":"trace-1","credential":{
                                  "type":"verification_code",
                                  "values":{"destination":"user@example.com"}}}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIAL"));
    }

    @Test
    void rejectsUnsupportedPluginType() throws Exception {
        mockMvc.perform(post("/api/bff/v2.0/public/authenticate/saml/authenticate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"traceId":"trace-1","credential":{
                                  "type":"password","values":{"username":"admin","password":"admin123"}}}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PLUGIN_TYPE_MISMATCH"));

        verifyNoInteractions(unsupportedPlugin);
    }

    @Test
    void returnsPluginFailureWithoutRecordingIdentity() throws Exception {
        when(traceRepository.findById("trace-1")).thenReturn(Optional.of(emailTrace()));
        when(codePlugin.authenticate(any(AuthCredentialRequest.class), any()))
                .thenReturn(AuthResult.failure(
                        PluginErrorCode.VERIFICATION_CODE_INVALID, "Invalid code"));

        mockMvc.perform(post("/api/bff/v2.0/public/authenticate/email-code/authenticate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"traceId":"trace-1","credential":{
                                  "type":"verification_code",
                                  "values":{"destination":"user@example.com","code":"000000"}}}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("VERIFICATION_CODE_INVALID"));

        verify(traceRepository, never()).updateAuthResult(any(), any(), anyLong(), any(), any(),
                org.mockito.ArgumentMatchers.anyBoolean());
    }

    @Test
    void removedLegacyEndpointsAreNotMapped() throws Exception {
        mockMvc.perform(post("/api/bff/v2.0/public/authenticate/password/validate_password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"traceId":"trace-1","username":"admin","password":"admin123"}
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        mockMvc.perform(post("/api/bff/v2.0/public/authenticate/email-code/validate_verification_code")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"traceId":"trace-1","destination":"user@example.com","code":"123456"}
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void rejectsConsumedTraceOnReplay() throws Exception {
        AuthTrace consumed = emailTrace();
        consumed.setStatus(TraceStatus.CONSUMED);
        when(traceRepository.findById("trace-1")).thenReturn(Optional.of(consumed));

        mockMvc.perform(post("/api/bff/v2.0/public/authenticate/email-code/authenticate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"traceId":"trace-1","credential":{
                                  "type":"verification_code",
                                  "values":{"destination":"user@example.com","code":"123456"}}}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("LOGIN_TRACE_ID_EXPIRED"));

        verify(codePlugin, never()).authenticate(any(AuthCredentialRequest.class), any());
    }

    private void stubCredentialFailure(InlineAuthenticationPlugin plugin) {
        when(plugin.authenticate(any(AuthCredentialRequest.class), any()))
                .thenThrow(new AuthenticationPluginException(
                        PluginErrorCode.INVALID_CREDENTIAL, "INVALID_CREDENTIAL"));
    }

    private void stubCredentialFailure(VerificationCodeAuthenticationPlugin plugin) {
        when(plugin.authenticate(any(AuthCredentialRequest.class), any()))
                .thenThrow(new AuthenticationPluginException(
                        PluginErrorCode.INVALID_CREDENTIAL, "INVALID_CREDENTIAL"));
    }

    private void stubPasswordSuccess() {
        when(traceRepository.findById("trace-1")).thenReturn(Optional.of(passwordTrace()));
        when(passwordPlugin.authenticate(any(AuthCredentialRequest.class), any()))
                .thenReturn(AuthResult.success("admin", 1L, "E0001", "Administrator"));
        when(traceRepository.updateAuthResult("trace-1", "admin", 1L,
                "Administrator", null, true)).thenReturn(1);
    }

    private void stubVerificationCodeSuccess() {
        when(traceRepository.findById("trace-1")).thenReturn(Optional.of(emailTrace()));
        when(codePlugin.authenticate(any(AuthCredentialRequest.class), any()))
                .thenReturn(AuthResult.success("admin", 1L, "E0001", "Administrator"));
        when(traceRepository.updateAuthResult("trace-1", "admin", 1L,
                "Administrator", null, true)).thenReturn(1);
    }

    private AuthTrace passwordTrace() {
        return trace("system_plugin_password", "password", "auth_uuid_password");
    }

    private AuthTrace emailTrace() {
        return trace("system_plugin_email_code", "email-code", "auth_uuid_email_code");
    }

    private AuthTrace trace(String pluginId, String instanceId, String uuid) {
        AuthTrace trace = new AuthTrace();
        trace.setTraceId("trace-1");
        trace.setAuthenticationPluginId(pluginId);
        trace.setAuthenticationPluginInstanceId(instanceId);
        trace.setAuthenticationPluginInstanceUuid(uuid);
        trace.setLoginStateId("login-1");
        trace.setStatus(TraceStatus.PENDING);
        trace.setCreatedAt(1L);
        trace.setExpiresAt(4102444800L);
        return trace;
    }

    private AuthenticationPluginInstance instance(String instanceId, String pluginId, String uuid) {
        AuthenticationPluginInstance auth = new AuthenticationPluginInstance();
        auth.setAuthenticationPluginInstanceUuid(uuid);
        auth.setAuthenticationPluginInstanceId(instanceId);
        auth.setAuthenticationPluginId(pluginId);
        auth.setEnabled(true);
        auth.setSecurityLevel(5);
        return auth;
    }
}
