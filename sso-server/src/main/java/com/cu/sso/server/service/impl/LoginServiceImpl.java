package com.cu.sso.server.service.impl;

import com.cu.sso.application.core.ApplicationPlugin;
import com.cu.sso.application.core.ApplicationPluginRegistry;
import com.cu.sso.application.core.host.ApplicationRegistry;
import com.cu.sso.application.core.model.ApplicationAuthorizeRequest;
import com.cu.sso.application.core.model.ApplicationPluginInstanceView;
import com.cu.sso.application.core.model.ApplicationSessionView;
import com.cu.sso.application.core.model.CrossSiteRedirectDirective;
import com.cu.sso.server.application.ApplicationSessionViewFactory;
import com.cu.sso.server.config.AppProperties;
import com.cu.sso.server.controller.dto.FetchResultResponse;
import com.cu.sso.server.controller.dto.FinishAuthResult;
import com.cu.sso.server.controller.dto.LogoutResponse;
import com.cu.sso.server.exception.BusinessException;
import com.cu.sso.server.exception.ErrorCode;
import com.cu.sso.server.model.*;
import com.cu.sso.plugin.core.AuthenticationPlugin;
import com.cu.sso.plugin.core.PluginRegistry;
import com.cu.sso.server.plugin.PluginParamsConverter;
import com.cu.sso.server.repository.*;
import com.cu.sso.user.directory.UserView;
import com.cu.sso.user.directory.UserDirectory;
import com.cu.sso.server.service.BeginAuthResult;
import com.cu.sso.server.service.ListAuthResult;
import com.cu.sso.server.service.LoginInitResult;
import com.cu.sso.server.service.LoginService;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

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

    /** 用户身份目录。 */
    private final UserDirectory userDirectory;

    /** 通用应用注册表。 */
    private final ApplicationRegistry applicationRegistry;

    /** 应用插件会话视图工厂。 */
    private final ApplicationSessionViewFactory sessionViewFactory;

    /** 认证插件实例仓储。 */
    private final AuthenticationPluginInstanceRepository instanceRepository;

    /** 认证插件注册表。 */
    private final PluginRegistry pluginRegistry;

    /** sp_code 解密器。 */
    private final SpCodeCipher spCodeCipher;

    /** 会话 cookie 读写器。 */
    private final SessionCookieManager sessionCookieManager;

    /** 登录态浏览器绑定服务。 */
    private final LoginStateBindingService loginStateBindingService;

    /** JSON 序列化器，用于把 spCodePayload 存成 JSON 文本。 */
    private final ObjectMapper objectMapper;

    /** 应用配置，提供登录态、轨迹、会话等 TTL。 */
    private final AppProperties appProperties;

    public LoginServiceImpl(LoginStateRepository loginStateRepository,
                            AuthTraceRepository authTraceRepository,
                            LoginSessionRepository loginSessionRepository,
                            ApplicationPluginRegistry applicationPluginRegistry,
                            UserDirectory userDirectory,
                            ApplicationRegistry applicationRegistry,
                            ApplicationSessionViewFactory sessionViewFactory,
                            AuthenticationPluginInstanceRepository instanceRepository,
                            PluginRegistry pluginRegistry,
                            SpCodeCipher spCodeCipher,
                            SessionCookieManager sessionCookieManager,
                            LoginStateBindingService loginStateBindingService,
                            ObjectMapper objectMapper,
                            AppProperties appProperties) {
        this.loginStateRepository = loginStateRepository;
        this.authTraceRepository = authTraceRepository;
        this.loginSessionRepository = loginSessionRepository;
        this.applicationPluginRegistry = applicationPluginRegistry;
        this.userDirectory = userDirectory;
        this.applicationRegistry = applicationRegistry;
        this.sessionViewFactory = sessionViewFactory;
        this.instanceRepository = instanceRepository;
        this.pluginRegistry = pluginRegistry;
        this.spCodeCipher = spCodeCipher;
        this.sessionCookieManager = sessionCookieManager;
        this.loginStateBindingService = loginStateBindingService;
        this.objectMapper = objectMapper;
        this.appProperties = appProperties;
    }

    /**
     * 创建登录态：携带 sp_code 时解密并解析目标应用、缓存回跳载荷；
     * 未携带时使用默认应用。命中已有登录会话时绑定会话并直接推进状态机。
     */
    @Override
    public LoginInitResult initLoginState(String spCode, HttpServletRequest request, HttpServletResponse response) {
        if (spCode != null && !spCode.isBlank()) {
            // 带 sp_code 表示由某个 SP 发起登录：先验明载荷，再按 applicationId 找目标应用。
            SpCodePayload payload = spCodeCipher.decrypt(spCode);
            ApplicationPluginInstanceView application = applicationRegistry
                    .findByApplicationPluginInstanceId(payload.getApplicationPluginInstanceId())
                    .orElseThrow(() -> new BusinessException(ErrorCode.APP_NOT_FOUND,
                            "Application not found: " + payload.getApplicationPluginInstanceId()));
            return createLoginState(application, payload, request, response);
        }

        ApplicationPluginInstanceView defaultApplication = applicationRegistry.findDefault()
                .orElseThrow(() -> new BusinessException(ErrorCode.APP_NOT_FOUND, "Default application not found"));
        return createLoginState(defaultApplication, null, request, response);
    }

    /**
     * 由通用应用授权入口创建登录态：应用与授权参数已由应用插件解析完成，
     * 宿主只负责持久化回跳上下文与推进已有会话。
     */
    @Override
    public LoginInitResult initLoginState(ApplicationPluginInstanceView application,
                                          ApplicationAuthorizeRequest authorizeRequest,
                                          HttpServletRequest request,
                                          HttpServletResponse response) {
        SpCodePayload payload = new SpCodePayload();
        payload.setSpRedirectUrl(authorizeRequest.getRedirectUri());
        payload.setApplicationPluginInstanceId(application.getApplicationPluginInstanceId());
        payload.setHttpMethod(authorizeRequest.getHttpMethod());
        payload.setParameters(authorizeRequest.getParameters());
        payload.setPostParameters(List.of());
        return createLoginState(application, payload, request, response);
    }

    /** 以插件已解析的应用与回跳载荷创建登录态，并处理已有会话复用。 */
    private LoginInitResult createLoginState(ApplicationPluginInstanceView application,
                                             SpCodePayload payload,
                                             HttpServletRequest request,
                                             HttpServletResponse response) {
        String spCodePayloadJson = payload == null ? null : toJson(payload);

        // 登录态只保存流程开始时间与过期时间；后续阶段推进不会自动延长有效期。
        long now = Instant.now().getEpochSecond();
        LoginState loginState = new LoginState();
        loginState.setLoginStateId("LS_" + UUID.randomUUID().toString().replace("-", ""));
        loginState.setStage(LoginStage.WAIT_STEP1_AUTHN);
        loginState.setLoginFlow("sso");
        loginState.setApplicationPluginInstanceId(application.getApplicationPluginInstanceId());
        loginState.setApplicationName(application.getName());
        loginState.setSpCodePayload(spCodePayloadJson);
        loginState.setCheckApplicationPermission(true);
        loginState.setCreatedAt(now);
        loginState.setExpiresAt(now + appProperties.getLoginStateTtlSeconds());

        // 检查已有会话（SSO 复用）：只有 cookie 中的会话仍存在时，才把新登录态绑定到该会话。
        String existingSessionId = sessionCookieManager.readSessionId(request);
        if (existingSessionId != null) {
            Optional<LoginSession> sessionOpt = loginSessionRepository.findById(existingSessionId);
            if (sessionOpt.isPresent()) {
                LoginSession existingSession = sessionOpt.get();
                loginState.setBindSessionId(existingSessionId);
                loginState.setUserId(existingSession.getUserId());

                // 复用会话也要经过状态机，由它刷新会话时间并重新写入 cookie。
                LoginFlowEngine engine = new LoginFlowEngine(loginState, loginSessionRepository,
                        userDirectory, request, appProperties.getSessionTtlSeconds());
                LoginStage newStage = engine.next(LoginStage.WAIT_STEP1_AUTHN);
                loginState.setStage(newStage);
                if (engine.getSessionIdToWrite() != null) {
                    sessionCookieManager.writeSessionCookie(response, engine.getSessionIdToWrite());
                }
            }
        }

        // 无论是否需要认证，都先保存登录态，再把 ID 与当前步骤返回前端。
        loginStateRepository.save(loginState);
        loginStateBindingService.bind(loginState, response);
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
        // 撤销只允许发生在已进入第二步认证时；其他阶段没有可回退的第一步结果。
        if (loginState.getStage() != LoginStage.WAIT_STEP2_AUTHN) {
            throw new BusinessException(ErrorCode.STAGE_NOT_ALLOWED, "Can only undo from WAIT_STEP2_AUTHN");
        }
        loginState.setStage(LoginStage.WAIT_STEP1_AUTHN);
        // 清除第一步与第二步认证结果、用户身份以及相关标记，防止后续流程误用旧结果。
        loginState.setStep1AuthnSourceUuid(null);
        loginState.setStep2AuthnSourceUuid(null);
        loginState.setRequire2Fa(false);
        loginState.setRequireStep2Authns(null);
        loginState.setRequireSetPassword(false);
        loginState.setRequireSetPasswordReason(null);
        loginState.setUserId(null);
        // 白名单也清空，下一次 list_first_authns 会按最新认证源配置重新生成。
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
        List<AuthenticationPluginInstance> instances = instanceRepository.findAll();
        List<AuthInfoDto> items = new ArrayList<>();
        List<String> uuids = new ArrayList<>();

        for (AuthenticationPluginInstance auth : instances) {
            // 停用的认证源即使有对应插件，也不能出现在登录页。
            if (!auth.isEnabled()) {
                continue;
            }
            Optional<AuthenticationPlugin> pluginOpt = pluginRegistry.findByAuthenticationPluginId(auth.getAuthenticationPluginId());
            // 插件未注册或不支持第一步认证时，同样不向前端展示。
            if (pluginOpt.isEmpty() || !pluginOpt.get().supportFirstAuth()) {
                continue;
            }
            AuthInfoDto dto = new AuthInfoDto();
            dto.setName(auth.getName());
            dto.setAuthenticationPluginInstanceUuid(auth.getAuthenticationPluginInstanceUuid());
            dto.setAuthenticationPluginInstanceId(auth.getAuthenticationPluginInstanceId());
            dto.setAuthenticationPluginId(auth.getAuthenticationPluginId());
            dto.setAuthType(pluginOpt.get().authType().name());
            dto.setSecurityLevel(auth.getSecurityLevel());
            dto.setEnabled(auth.isEnabled());
            dto.setAutoLogin(false);
            items.add(dto);
            // 同步收集 UUID 白名单，发起认证时会再次校验，防止跳过列表直接选择认证源。
            uuids.add(auth.getAuthenticationPluginInstanceUuid());
        }

        // 白名单随登录态持久化；空列表表示本次没有可选认证源，也不限制具体 UUID。
        loginState.setRequireStep1Authns(uuids);
        loginStateRepository.update(loginState);
        return new ListAuthResult(5, items);
    }

    /** 仅 WAIT_STEP1_AUTHN 阶段可用：校验认证源启用与白名单，创建 PENDING 轨迹并返回插件生成的认证入口 URL。 */
    @Override
    public BeginAuthResult beginFirstAuth(LoginState loginState, String authenticationPluginInstanceId, String redirectUri) {
        if (loginState.getStage() != LoginStage.WAIT_STEP1_AUTHN) {
            throw new BusinessException(ErrorCode.STAGE_NOT_ALLOWED, "begin_first_auth requires WAIT_STEP1_AUTHN");
        }

        // 按对外认证源 ID 找配置，并确认该源仍处于启用状态。
        AuthenticationPluginInstance instance = instanceRepository.findByAuthenticationPluginInstanceId(authenticationPluginInstanceId)
                .orElseThrow(() -> new BusinessException(ErrorCode.AUTHENTICATION_PLUGIN_INSTANCE_NOT_FOUND,
                        "Authentication plugin instance not found: " + authenticationPluginInstanceId));
        if (!instance.isEnabled()) {
            throw new BusinessException(ErrorCode.AUTHENTICATION_PLUGIN_INSTANCE_DISABLED);
        }

        // 非空白名单才做限制；未调用过 list_first_authns 时不阻断直接发起认证。
        if (loginState.getRequireStep1Authns() != null
                && !loginState.getRequireStep1Authns().isEmpty()
                && !loginState.getRequireStep1Authns().contains(instance.getAuthenticationPluginInstanceUuid())) {
            throw new BusinessException(ErrorCode.AUTHENTICATION_PLUGIN_INSTANCE_NOT_IN_WHITELIST);
        }

        // 认证插件实例只是配置，实际认证行为由 authenticationPluginId 对应的插件实现。
        AuthenticationPlugin plugin = pluginRegistry.findByAuthenticationPluginId(instance.getAuthenticationPluginId())
                .orElseThrow(() -> new BusinessException(ErrorCode.PLUGIN_NOT_FOUND,
                        "Plugin not found: " + instance.getAuthenticationPluginId()));

        // 先创建可回调、可查询的认证轨迹，再让插件生成跳转地址或内联认证入口。
        String traceId = UUID.randomUUID().toString().replace("-", "");
        long now = Instant.now().getEpochSecond();

        AuthTrace trace = new AuthTrace();
        trace.setTraceId(traceId);
        trace.setAuthenticationPluginId(instance.getAuthenticationPluginId());
        trace.setAuthenticationPluginInstanceUuid(instance.getAuthenticationPluginInstanceUuid());
        trace.setAuthenticationPluginInstanceId(instance.getAuthenticationPluginInstanceId());
        trace.setLoginStateId(loginState.getLoginStateId());
        trace.setRedirectUri(redirectUri);
        trace.setStatus(TraceStatus.PENDING);
        trace.setAuthSuccess(false);
        trace.setCreatedAt(now);
        trace.setExpiresAt(now + appProperties.getTraceTtlSeconds());
        authTraceRepository.save(trace);

        String locationURL = plugin.buildAuthUrl(
                PluginParamsConverter.toAuthenticationPluginInstanceView(instance), traceId, redirectUri);
        return new BeginAuthResult(locationURL, traceId);
    }

    /** 仅 WAIT_STEP1_AUTHN 阶段可用：校验 trace 归属与成功状态、原子消费 trace、校验账号可用性，然后推进状态机。 */
    @Override
    @Transactional
    public FinishAuthResult finishFirstAuth(LoginState loginState, String traceId,
                                            HttpServletRequest request, HttpServletResponse response) {
        if (loginState.getStage() != LoginStage.WAIT_STEP1_AUTHN) {
            throw new BusinessException(ErrorCode.STAGE_NOT_ALLOWED, "finish_first_auth requires WAIT_STEP1_AUTHN");
        }

        // 轨迹不存在或已过期时统一报登录轨迹失效。
        AuthTrace trace = authTraceRepository.findById(traceId)
                .orElseThrow(() -> new BusinessException(ErrorCode.LOGIN_TRACE_ID_EXPIRED));

        // 只有回调已写入成功结果的轨迹才能进入登录流程。
        if (!trace.isAuthSuccess()) {
            throw new BusinessException(ErrorCode.AUTHENTICATION_FAILED);
        }

        // 防止拿其他登录态产生的成功轨迹完成当前登录。
        if (!loginState.getLoginStateId().equals(trace.getLoginStateId())) {
            throw new BusinessException(ErrorCode.TRACE_NOT_MATCH_LOGIN_STATE);
        }

        // 认证源还必须属于当前登录态允许的第一步认证源范围。
        if (loginState.getRequireStep1Authns() != null
                && !loginState.getRequireStep1Authns().isEmpty()
                && !loginState.getRequireStep1Authns().contains(trace.getAuthenticationPluginInstanceUuid())) {
            throw new BusinessException(ErrorCode.AUTHENTICATION_PLUGIN_INSTANCE_NOT_IN_WHITELIST);
        }

        // 先确认本地账号仍可用，再消费一次性轨迹，避免账号异常时 trace 被提前耗尽。
        Long traceUserId = trace.getUserId();
        if (traceUserId == null) {
            throw new BusinessException(ErrorCode.USER_NOT_FOUND);
        }
        UserView account = userDirectory.findById(traceUserId)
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

        // 通过带状态条件的 UPDATE 原子消费；并发或重复请求只有一个能成功。
        int consumed = authTraceRepository.consumeTrace(traceId);
        if (consumed == 0) {
            throw new BusinessException(ErrorCode.TRACE_ALREADY_CONSUMED);
        }

        // 把已确认的认证源与用户身份写入登录态，供状态机和结果阶段使用。
        loginState.setStep1AuthnSourceUuid(trace.getAuthenticationPluginInstanceUuid());
        loginState.setUserId(account.getId());

        // 从第一步认证继续推进：Demo 会跳过 2FA 与改密，直接建立会话并进入 LOGIN_COMPLETE。
        LoginFlowEngine engine = new LoginFlowEngine(loginState, loginSessionRepository,
                userDirectory, request, appProperties.getSessionTtlSeconds());
        LoginStage newStage = engine.next(LoginStage.WAIT_STEP1_AUTHN);
        loginState.setStage(newStage);
        // 以原阶段为条件更新，防止同一登录态的并发 finish 建立多个会话。
        int updated = loginStateRepository.updateIfStage(loginState, LoginStage.WAIT_STEP1_AUTHN);
        if (updated != 1) {
            throw new BusinessException(ErrorCode.STAGE_NOT_ALLOWED);
        }

        String sessionId = engine.getSessionIdToWrite();
        if (sessionId != null && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    sessionCookieManager.writeSessionCookie(response, sessionId);
                }
            });
        }

        // needBind、needComplement、redirectUri 当前未启用，固定返回 false、false、null。
        return new FinishAuthResult(LoginSteps.fromLoginState(loginState), false, false, null);
    }

    /** 仅 LOGIN_COMPLETE 阶段可用：按目标应用插件生成 CSRD，并把登录态置为 FINISHED。 */
    @Override
    @Transactional
    public FetchResultResponse fetchResult(LoginState loginState,
                                           HttpServletRequest request, HttpServletResponse response) {
        if (loginState.getStage() != LoginStage.LOGIN_COMPLETE) {
            throw new BusinessException(ErrorCode.STAGE_NOT_ALLOWED, "fetch_result requires LOGIN_COMPLETE");
        }

        // 按登录态记录的应用解析所属插件；应用在登录期间被停用时不允许继续签发协议凭据。
        ApplicationPluginInstanceView application = applicationRegistry
                .findByApplicationPluginInstanceId(loginState.getApplicationPluginInstanceId())
                .orElseThrow(() -> new BusinessException(ErrorCode.APP_NOT_FOUND));
        ApplicationPlugin plugin = applicationPluginRegistry
                .findByApplicationPluginId(application.getApplicationPluginId())
                .orElseThrow(() -> new BusinessException(ErrorCode.APPLICATION_PLUGIN_NOT_FOUND,
                        "Application plugin not found: " + application.getApplicationPluginId()));

        ApplicationSessionView sessionView = sessionViewFactory.from(loginState, application);
        CrossSiteRedirectDirective csrd = plugin.finishAuthorization(sessionView);

        // 先生成结果再结束登录态，确保终态只在成功取得 CSRD 后落库。
        loginState.setStage(LoginStage.FINISHED);
        loginStateRepository.update(loginState);
        loginStateBindingService.clear(response);

        FetchResultResponse fetchResponse = new FetchResultResponse();
        fetchResponse.setCrossSiteRedirectDirective(csrd);
        return fetchResponse;
    }

    /** 删除当前会话 cookie 对应的登录会话，并清理会话与 CSRF cookie。 */
    @Override
    public LogoutResponse logout(HttpServletRequest request, HttpServletResponse response) {
        // 没有会话 cookie 时无需删除数据库记录，但仍需清理浏览器可能残留的其他 cookie。
        String sessionId = sessionCookieManager.readSessionId(request);
        if (sessionId != null) {
            loginSessionRepository.deleteById(sessionId);
        }
        sessionCookieManager.clearAllCookies(response);
        loginStateBindingService.clear(response);
        return new LogoutResponse("/sp/index.html", List.of());
    }

    /** 序列化为 JSON；失败抛出 RuntimeException。 */
    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (JacksonException e) {
            throw new RuntimeException("Failed to serialize to JSON", e);
        }
    }
}
