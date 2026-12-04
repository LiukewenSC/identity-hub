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

/**
 * 登录流程服务实现：负责登录态创建与持久化、认证源校验、trace 原子消费、
 * 状态机推进、会话绑定与登出。
 *
 * @author kewen
 * @since 2026-09-25
 */
@Service
public class LoginServiceImpl implements LoginService {

    /** 日志。 */
    private static final Logger log = LoggerFactory.getLogger(LoginServiceImpl.class);

    /** 登录态仓储。 */
    private final LoginStateRepository loginStateRepository;

    /** 认证轨迹仓储。 */
    private final AuthTraceRepository authTraceRepository;

    /** 登录会话仓储。 */
    private final LoginSessionRepository loginSessionRepository;

    /** 应用插件注册表，fetch_result 时生成 CSRD。 */
    private final ApplicationPluginRegistry applicationPluginRegistry;

    /** 用户账号仓储。 */
    private final UdAccountRepository udAccountRepository;

    /** OAuth2 应用仓储。 */
    private final OAuthApplicationRepository oAuthApplicationRepository;

    /** 企业认证源仓储。 */
    private final EnterpriseAuthRepository enterpriseAuthRepository;

    /** 认证插件注册表。 */
    private final PluginRegistry pluginRegistry;

    /** sp_code 解密器。 */
    private final SpCodeCipher spCodeCipher;

    /** 会话 cookie 读写器。 */
    private final SessionCookieManager sessionCookieManager;

    /** JSON 序列化器，用于把 spCodePayload 存成 JSON 文本。 */
    private final ObjectMapper objectMapper;

    /** 应用配置，提供登录态、轨迹、会话等 TTL。 */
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

    /**
     * 创建登录态：携带 sp_code 时解密并解析目标应用、缓存回跳载荷，否则使用默认应用 demo_app；
     * 命中已有登录会话时绑定会话并直接推进状态机。
     */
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

    /** 只读返回当前登录步骤快照。 */
    @Override
    public LoginSteps querySteps(LoginState loginState) {
        return LoginSteps.fromLoginState(loginState);
    }

    /** 仅 WAIT_STEP2_AUTHN 阶段可用：回到第一步并清空认证中间字段（含 require2Fa、改密标记）。 */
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

    /** 仅 WAIT_STEP1_AUTHN 阶段可用：返回启用且支持第一步认证的认证源，并把 UUID 列表写入登录态白名单。 */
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

    /** 仅 WAIT_STEP1_AUTHN 阶段可用：校验认证源启用与白名单，创建 PENDING 轨迹并返回插件生成的认证入口 URL。 */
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

    /** 仅 WAIT_STEP1_AUTHN 阶段可用：校验 trace 归属与成功状态、原子消费 trace、校验账号可用性，然后推进状态机。 */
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

    /** 仅 LOGIN_COMPLETE 阶段可用：解析 spCodePayload 还原回跳地址与 state，生成 CSRD，并把登录态置为 FINISHED。 */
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

    /** 删除当前会话 cookie 对应的登录会话，并清理会话与 CSRF cookie。 */
    @Override
    public LogoutResponse logout(HttpServletRequest request, HttpServletResponse response) {
        String sessionId = sessionCookieManager.readSessionId(request);
        if (sessionId != null) {
            loginSessionRepository.deleteById(sessionId);
        }
        sessionCookieManager.clearAllCookies(response);
        return new LogoutResponse("/sp/index.html", List.of());
    }

    /** 序列化为 JSON；失败抛出 RuntimeException。 */
    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Failed to serialize to JSON", e);
        }
    }
}
