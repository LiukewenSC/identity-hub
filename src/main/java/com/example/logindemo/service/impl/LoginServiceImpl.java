package com.example.logindemo.service.impl;

import com.example.logindemo.config.AppProperties;
import com.example.logindemo.controller.dto.FetchResultResponse;
import com.example.logindemo.controller.dto.FinishAuthResult;
import com.example.logindemo.controller.dto.LogoutResponse;
import com.example.logindemo.exception.BusinessException;
import com.example.logindemo.exception.ErrorCode;
import com.example.logindemo.model.*;
import com.example.logindemo.plugin.AuthenticationPlugin;
import com.example.logindemo.plugin.PluginRegistry;
import com.example.logindemo.application.ApplicationPluginRegistry;
import com.example.logindemo.repository.*;
import com.example.logindemo.service.BeginAuthResult;
import com.example.logindemo.service.ListAuthResult;
import com.example.logindemo.service.LoginInitResult;
import com.example.logindemo.service.LoginService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class LoginServiceImpl implements LoginService {

    private static final Logger log = LoggerFactory.getLogger(LoginServiceImpl.class);

    private final LoginStateRepository loginStateRepository;
    private final AuthTraceRepository authTraceRepository;
    private final LoginSessionRepository loginSessionRepository;
    private final ApplicationPluginRegistry applicationPluginRegistry;
    private final UdAccountRepository udAccountRepository;
    private final OAuthApplicationRepository oAuthApplicationRepository;
    private final EnterpriseAuthRepository enterpriseAuthRepository;
    private final PluginRegistry pluginRegistry;
    private final SpCodeCipher spCodeCipher;
    private final SessionCookieManager sessionCookieManager;
    private final ObjectMapper objectMapper;
    private final AppProperties appProperties;

    public LoginServiceImpl(LoginStateRepository loginStateRepository,
                            AuthTraceRepository authTraceRepository,
                            LoginSessionRepository loginSessionRepository,
                            ApplicationPluginRegistry applicationPluginRegistry,
                            UdAccountRepository udAccountRepository,
                            OAuthApplicationRepository oAuthApplicationRepository,
                            EnterpriseAuthRepository enterpriseAuthRepository,
                            PluginRegistry pluginRegistry,
                            SpCodeCipher spCodeCipher,
                            SessionCookieManager sessionCookieManager,
                            ObjectMapper objectMapper,
                            AppProperties appProperties) {
        this.loginStateRepository = loginStateRepository;
        this.authTraceRepository = authTraceRepository;
        this.loginSessionRepository = loginSessionRepository;
        this.applicationPluginRegistry = applicationPluginRegistry;
        this.udAccountRepository = udAccountRepository;
        this.oAuthApplicationRepository = oAuthApplicationRepository;
        this.enterpriseAuthRepository = enterpriseAuthRepository;
        this.pluginRegistry = pluginRegistry;
        this.spCodeCipher = spCodeCipher;
        this.sessionCookieManager = sessionCookieManager;
        this.objectMapper = objectMapper;
        this.appProperties = appProperties;
    }

    @Override
    public LoginInitResult initLoginState(String spCode, HttpServletRequest request, HttpServletResponse response) {
        String applicationId;
        String applicationName;
        String spCodePayloadJson = null;

        if (spCode != null && !spCode.isBlank()) {
            SpCodePayload payload = spCodeCipher.decrypt(spCode);
            spCodePayloadJson = toJson(payload);
            OAuthApplication app = oAuthApplicationRepository.findByApplicationId(payload.getApplicationId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.APP_NOT_FOUND,
                            "Application not found: " + payload.getApplicationId()));
            applicationId = app.getApplicationId();
            applicationName = app.getApplicationName();
        } else {
            OAuthApplication defaultApp = oAuthApplicationRepository.findByClientId("demo_app")
                    .orElseThrow(() -> new BusinessException(ErrorCode.APP_NOT_FOUND, "Default application not found"));
            applicationId = defaultApp.getApplicationId();
            applicationName = defaultApp.getApplicationName();
        }

        long now = Instant.now().getEpochSecond();
        LoginState loginState = new LoginState();
        loginState.setLoginStateId("LS_" + UUID.randomUUID().toString().replace("-", ""));
        loginState.setStage(LoginStage.WAIT_STEP1_AUTHN);
        loginState.setLoginFlow("sso");
        loginState.setApplicationId(applicationId);
        loginState.setApplicationName(applicationName);
        loginState.setSpCodePayload(spCodePayloadJson);
        loginState.setCheckApplicationPermission(true);
        loginState.setCreatedAt(now);
        loginState.setExpiresAt(now + appProperties.getLoginStateTtlSeconds());

        // Check for existing session (SSO reuse)
        String existingSessionId = sessionCookieManager.readSessionId(request);
        if (existingSessionId != null) {
            Optional<LoginSession> sessionOpt = loginSessionRepository.findById(existingSessionId);
            if (sessionOpt.isPresent()) {
                LoginSession existingSession = sessionOpt.get();
                loginState.setBindSessionId(existingSessionId);
                loginState.setUdAccountUuid(existingSession.getUdAccountUuid());

                LoginFlowEngine engine = new LoginFlowEngine(loginState, loginSessionRepository,
                        udAccountRepository, sessionCookieManager, request, response,
                        appProperties.getSessionTtlSeconds());
                LoginStage newStage = engine.next(LoginStage.WAIT_STEP1_AUTHN);
                loginState.setStage(newStage);
            }
        }

        loginStateRepository.save(loginState);
        return new LoginInitResult(loginState.getLoginStateId(), LoginSteps.fromLoginState(loginState));
    }

    @Override
    public LoginSteps querySteps(LoginState loginState) {
        return LoginSteps.fromLoginState(loginState);
    }

    @Override
    public LoginSteps undoStep1Authn(LoginState loginState) {
        if (loginState.getStage() != LoginStage.WAIT_STEP2_AUTHN) {
            throw new BusinessException(ErrorCode.STAGE_NOT_ALLOWED, "Can only undo from WAIT_STEP2_AUTHN");
        }
        loginState.setStage(LoginStage.WAIT_STEP1_AUTHN);
        loginState.setStep1AuthnSourceUuid(null);
        loginState.setStep2AuthnSourceUuid(null);
        loginState.setRequire2Fa(false);
        loginState.setRequireStep2Authns(null);
        loginState.setRequireSetPassword(false);
        loginState.setRequireSetPasswordReason(null);
        loginState.setUdAccountUuid(null);
        loginState.setRequireStep1Authns(null);
        loginStateRepository.update(loginState);
        return LoginSteps.fromLoginState(loginState);
    }

    @Override
    public ListAuthResult listFirstAuthns(LoginState loginState) {
        if (loginState.getStage() != LoginStage.WAIT_STEP1_AUTHN) {
            throw new BusinessException(ErrorCode.STAGE_NOT_ALLOWED, "list_first_authns requires WAIT_STEP1_AUTHN");
        }
        List<EnterpriseAuth> authSources = enterpriseAuthRepository.findAll();
        List<AuthInfoDto> items = new ArrayList<>();
        List<String> uuids = new ArrayList<>();

        for (EnterpriseAuth auth : authSources) {
            if (!auth.isEnabled()) {
                continue;
            }
            Optional<AuthenticationPlugin> pluginOpt = pluginRegistry.findByAuthId(auth.getAuthId());
            if (pluginOpt.isEmpty() || !pluginOpt.get().supportFirstAuth()) {
                continue;
            }
            AuthInfoDto dto = new AuthInfoDto();
            dto.setName(auth.getName());
            dto.setEnterpriseAuthUuid(auth.getEnterpriseAuthUuid());
            dto.setEnterpriseAuthId(auth.getEnterpriseAuthId());
            dto.setAuthId(auth.getAuthId());
            dto.setAuthType(auth.getAuthType().name());
            dto.setSecurityLevel(auth.getSecurityLevel());
            dto.setEnabled(auth.isEnabled());
            dto.setAutoLogin(false);
            items.add(dto);
            uuids.add(auth.getEnterpriseAuthUuid());
        }

        loginState.setRequireStep1Authns(uuids);
        loginStateRepository.update(loginState);
        return new ListAuthResult(5, items);
    }

    @Override
    public BeginAuthResult beginFirstAuth(LoginState loginState, String enterpriseAuthId, String redirectUri) {
        if (loginState.getStage() != LoginStage.WAIT_STEP1_AUTHN) {
            throw new BusinessException(ErrorCode.STAGE_NOT_ALLOWED, "begin_first_auth requires WAIT_STEP1_AUTHN");
        }

        EnterpriseAuth enterpriseAuth = enterpriseAuthRepository.findByEnterpriseAuthId(enterpriseAuthId)
                .orElseThrow(() -> new BusinessException(ErrorCode.AUTH_SOURCE_NOT_FOUND,
                        "Enterprise auth not found: " + enterpriseAuthId));
        if (!enterpriseAuth.isEnabled()) {
            throw new BusinessException(ErrorCode.AUTH_SOURCE_DISABLED);
        }

        if (loginState.getRequireStep1Authns() != null
                && !loginState.getRequireStep1Authns().isEmpty()
                && !loginState.getRequireStep1Authns().contains(enterpriseAuth.getEnterpriseAuthUuid())) {
            throw new BusinessException(ErrorCode.AUTH_SOURCE_NOT_IN_WHITELIST);
        }

        AuthenticationPlugin plugin = pluginRegistry.findByAuthId(enterpriseAuth.getAuthId())
                .orElseThrow(() -> new BusinessException(ErrorCode.PLUGIN_NOT_FOUND,
                        "Plugin not found: " + enterpriseAuth.getAuthId()));

        String traceId = UUID.randomUUID().toString().replace("-", "");
        long now = Instant.now().getEpochSecond();

        AuthTrace trace = new AuthTrace();
        trace.setTraceId(traceId);
        trace.setAuthId(enterpriseAuth.getAuthId());
        trace.setEnterpriseAuthUuid(enterpriseAuth.getEnterpriseAuthUuid());
        trace.setEnterpriseAuthId(enterpriseAuth.getEnterpriseAuthId());
        trace.setLoginStateId(loginState.getLoginStateId());
        trace.setRedirectUri(redirectUri);
        trace.setStatus(TraceStatus.PENDING);
        trace.setAuthSuccess(false);
        trace.setCreatedAt(now);
        trace.setExpiresAt(now + appProperties.getTraceTtlSeconds());
        authTraceRepository.save(trace);

        String locationURL = plugin.buildAuthUrl(traceId, enterpriseAuthId, redirectUri);
        return new BeginAuthResult(locationURL, traceId);
    }

    @Override
    public FinishAuthResult finishFirstAuth(LoginState loginState, String traceId,
                                            HttpServletRequest request, HttpServletResponse response) {
        if (loginState.getStage() != LoginStage.WAIT_STEP1_AUTHN) {
            throw new BusinessException(ErrorCode.STAGE_NOT_ALLOWED, "finish_first_auth requires WAIT_STEP1_AUTHN");
        }

        AuthTrace trace = authTraceRepository.findById(traceId)
                .orElseThrow(() -> new BusinessException(ErrorCode.LOGIN_TRACE_ID_EXPIRED));

        if (!trace.isAuthSuccess()) {
            throw new BusinessException(ErrorCode.AUTHENTICATION_FAILED);
        }

        if (!loginState.getLoginStateId().equals(trace.getLoginStateId())) {
            throw new BusinessException(ErrorCode.TRACE_NOT_MATCH_LOGIN_STATE);
        }

        if (loginState.getRequireStep1Authns() != null
                && !loginState.getRequireStep1Authns().isEmpty()
                && !loginState.getRequireStep1Authns().contains(trace.getEnterpriseAuthUuid())) {
            throw new BusinessException(ErrorCode.AUTH_SOURCE_NOT_IN_WHITELIST);
        }

        // ATOMIC CONSUME: prevent replay attacks
        int consumed = authTraceRepository.consumeTrace(traceId);
        if (consumed == 0) {
            throw new BusinessException(ErrorCode.TRACE_ALREADY_CONSUMED);
        }

        // Validate user
        UdAccount account = udAccountRepository.findByUuid(trace.getUserUuid())
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));
        if (!account.isEnabled()) {
            throw new BusinessException(ErrorCode.USER_IS_NOT_ENABLED);
        }
        if (account.isLocked()) {
            throw new BusinessException(ErrorCode.USER_IS_LOCKED);
        }
        if (account.isArchived()) {
            throw new BusinessException(ErrorCode.USER_IS_ARCHIVED);
        }

        // Write auth result to loginState
        loginState.setStep1AuthnSourceUuid(trace.getEnterpriseAuthUuid());
        loginState.setUdAccountUuid(account.getUuid());

        // Advance state machine
        LoginFlowEngine engine = new LoginFlowEngine(loginState, loginSessionRepository,
                udAccountRepository, sessionCookieManager, request, response,
                appProperties.getSessionTtlSeconds());
        LoginStage newStage = engine.next(LoginStage.WAIT_STEP1_AUTHN);
        loginState.setStage(newStage);
        loginStateRepository.update(loginState);

        return new FinishAuthResult(LoginSteps.fromLoginState(loginState), false, false, null);
    }

    @Override
    public FetchResultResponse fetchResult(LoginState loginState,
                                           HttpServletRequest request, HttpServletResponse response) {
        if (loginState.getStage() != LoginStage.LOGIN_COMPLETE) {
            throw new BusinessException(ErrorCode.STAGE_NOT_ALLOWED, "fetch_result requires LOGIN_COMPLETE");
        }

        // Parse spCodePayload to get the original SP request
        SpCodePayload spPayload = null;
        if (loginState.getSpCodePayload() != null && !loginState.getSpCodePayload().isBlank()) {
            try {
                spPayload = objectMapper.readValue(loginState.getSpCodePayload(), SpCodePayload.class);
            } catch (JsonProcessingException e) {
                throw new BusinessException(ErrorCode.INVALID_SP_CODE, "Failed to parse spCodePayload");
            }
        }

        // Extract redirectUri and state from spCodePayload
        String redirectUri = null;
        String state = null;

        if (spPayload != null) {
            redirectUri = spPayload.getSpRedirectUrl();
            if (spPayload.getParameters() != null) {
                for (KeyValue kv : spPayload.getParameters()) {
                    if ("state".equals(kv.getKey())) {
                        state = kv.getValue();
                        break;
                    }
                }
            }
        }

        // Generate CSRD via application plugin
        CrossSiteRedirectDirective csrd = applicationPluginRegistry.getDefaultPlugin()
                .generateCsrd(loginState, loginState.getUdAccountUuid(), redirectUri, state);

        // Mark login state as finished (one-time consumption)
        loginState.setStage(LoginStage.FINISHED);
        loginStateRepository.update(loginState);

        FetchResultResponse fetchResponse = new FetchResultResponse();
        fetchResponse.setCrossSiteRedirectDirective(csrd);
        return fetchResponse;
    }

    @Override
    public LogoutResponse logout(HttpServletRequest request, HttpServletResponse response) {
        String sessionId = sessionCookieManager.readSessionId(request);
        if (sessionId != null) {
            loginSessionRepository.deleteById(sessionId);
        }
        sessionCookieManager.clearAllCookies(response);
        return new LogoutResponse("/sp/index.html", List.of());
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Failed to serialize to JSON", e);
        }
    }
}
