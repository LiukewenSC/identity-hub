package com.cu.identityhub.kernel.login.service;

import com.cu.identityhub.kernel.web.security.SessionCookieManager;

import com.cu.identityhub.host.audit.AuditActions;
import com.cu.identityhub.host.audit.AuditActorType;
import com.cu.identityhub.host.audit.AuditCategory;
import com.cu.identityhub.host.audit.AuditEventCommand;
import com.cu.identityhub.host.audit.AuditOutcome;
import com.cu.identityhub.host.audit.AuditRecorder;
import com.cu.identityhub.kernel.audit.AuditRequestContexts;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;
import com.cu.identityhub.host.userdirectory.UserErrors;
import com.cu.identityhub.plugin.application.core.ApplicationPlugin;
import com.cu.identityhub.plugin.application.core.ApplicationPluginRegistry;
import com.cu.identityhub.plugin.application.core.host.ApplicationRegistry;
import com.cu.identityhub.plugin.application.core.model.ParsedAuthorizationRequest;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.core.model.ApplicationSessionView;
import com.cu.identityhub.plugin.application.core.model.CrossSiteRedirectDirective;
import com.cu.identityhub.core.cache.CacheEntry;
import com.cu.identityhub.core.file.FileUtils;
import com.cu.identityhub.host.file.FileStorageService;
import com.cu.identityhub.host.file.StoredFileView;
import com.cu.identityhub.plugin.authentication.core.AuthenticationPlugin;
import com.cu.identityhub.plugin.authentication.core.PluginRegistry;
import com.cu.identityhub.kernel.application.service.ApplicationSessionViewFactory;
import com.cu.identityhub.kernel.config.AppProperties;
import com.cu.identityhub.kernel.login.api.dto.FetchResultResp;
import com.cu.identityhub.kernel.login.service.FinishAuthResult;
import com.cu.identityhub.kernel.login.api.dto.LogoutResp;
import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.kernel.login.api.dto.AuthInfoResp;
import com.cu.identityhub.kernel.authentication.domain.AuthTrace;
import com.cu.identityhub.host.authentication.domain.AuthenticationPluginInstanceBo;
import com.cu.identityhub.kernel.login.domain.LoginSession;
import com.cu.identityhub.kernel.login.domain.LoginStage;
import com.cu.identityhub.kernel.login.domain.LoginState;
import com.cu.identityhub.kernel.login.domain.LoginStateContext;
import com.cu.identityhub.kernel.login.domain.LoginSteps;
import com.cu.identityhub.kernel.login.domain.SpCodePayload;
import com.cu.identityhub.kernel.authentication.domain.TraceStatus;
import com.cu.identityhub.kernel.authentication.support.PluginParamsConverter;
import com.cu.identityhub.host.authentication.AuthenticationSourceQueryService;
import com.cu.identityhub.kernel.login.service.BeginAuthResult;
import com.cu.identityhub.kernel.login.service.ListAuthResult;
import com.cu.identityhub.kernel.login.service.LoginInitResult;
import com.cu.identityhub.kernel.login.service.LoginService;
import com.cu.identityhub.kernel.authentication.store.AuthTraceStore;
import com.cu.identityhub.kernel.login.store.LoginSessionStore;
import com.cu.identityhub.kernel.login.store.LoginStateStore;
import com.cu.identityhub.host.userdirectory.LoginFailureService;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.cu.identityhub.host.userdirectory.UserView;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import com.cu.identityhub.host.application.ApplicationAccessDecisionService;
import com.cu.identityhub.host.application.ApplicationInstanceQueryService;
import com.cu.identityhub.host.application.domain.ApplicationPluginInstanceBo;
import com.cu.identityhub.host.application.error.ApplicationInstanceErrors;
import com.cu.identityhub.host.authentication.error.AuthenticationSourceErrors;
import com.cu.identityhub.kernel.authentication.error.AuthTraceErrors;
import com.cu.identityhub.kernel.login.error.LoginErrors;

/**
 * 登录流程服务实现：负责登录态创建与缓存、认证源校验、轨迹核验、
 * 状态机推进、会话绑定与登出。
 *
 * <p>流程状态提交使用单键 CAS：回调用认证轨迹 CAS，finish/fetch 用登录态 CAS。
 * 会话、轨迹是 TTL 派生物，CAS 失败时可能留下仅能靠 TTL 清理的孤儿。</p>
 *
 * @author kewen
 * @since 2026-09-25
 */
@Service
public class LoginServiceImpl implements LoginService {

    /** 日志。 */
    private static final Logger log = LoggerFactory.getLogger(LoginServiceImpl.class);

    /** 登录态缓存 Store。 */
    private final LoginStateStore loginStateStore;

    /** 认证轨迹缓存 Store。 */
    private final AuthTraceStore authTraceStore;

    /** 登录会话缓存 Store。 */
    private final LoginSessionStore loginSessionStore;

    /** 应用插件注册表，fetch_result 时生成 CSRD。 */
    private final ApplicationPluginRegistry applicationPluginRegistry;

    /** 用户身份目录。 */
    private final UserDirectory userDirectory;

    /** 通用应用注册表。 */
    private final ApplicationRegistry applicationRegistry;

    /** 应用插件会话视图工厂。 */
    private final ApplicationSessionViewFactory sessionViewFactory;

    /** 认证插件实例仓储。 */
    private final AuthenticationSourceQueryService instanceQueryService;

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

    /** 应用准入判定服务（规则在应用域，登录编排只在签发前调用）。 */
    private final ApplicationAccessDecisionService accessDecisionService;

    /**
     * 应用实例公开查询服务；登录态创建时经它读取宿主字段（含是否要求第二步），
     * 因为插件侧的应用视图不携带宿主策略字段，快照只能取自宿主记录。
     */
    private final ApplicationInstanceQueryService applicationInstanceQueryService;

    /** 登录失败服务，提供临时锁定兜底判定。 */
    private final LoginFailureService loginFailureService;

    /** 审计记录入口；记录失败不影响登录流程。 */
    private final AuditRecorder auditRecorder;

    /** 文件存储服务，仅用于公开登录面读取认证源自定义图标。 */
    private final FileStorageService fileStorageService;

    public LoginServiceImpl(LoginStateStore loginStateStore,
                            AuthTraceStore authTraceStore,
                            LoginSessionStore loginSessionStore,
                            ApplicationPluginRegistry applicationPluginRegistry,
                            UserDirectory userDirectory,
                            ApplicationRegistry applicationRegistry,
                            ApplicationSessionViewFactory sessionViewFactory,
                            AuthenticationSourceQueryService instanceQueryService,
                            PluginRegistry pluginRegistry,
                            SpCodeCipher spCodeCipher,
                            SessionCookieManager sessionCookieManager,
                            LoginStateBindingService loginStateBindingService,
                            ObjectMapper objectMapper,
                            AppProperties appProperties,
                            ApplicationAccessDecisionService accessDecisionService,
                            ApplicationInstanceQueryService applicationInstanceQueryService,
                            LoginFailureService loginFailureService,
                            AuditRecorder auditRecorder,
                            FileStorageService fileStorageService) {
        this.loginStateStore = loginStateStore;
        this.authTraceStore = authTraceStore;
        this.loginSessionStore = loginSessionStore;
        this.applicationPluginRegistry = applicationPluginRegistry;
        this.userDirectory = userDirectory;
        this.applicationRegistry = applicationRegistry;
        this.sessionViewFactory = sessionViewFactory;
        this.instanceQueryService = instanceQueryService;
        this.pluginRegistry = pluginRegistry;
        this.spCodeCipher = spCodeCipher;
        this.sessionCookieManager = sessionCookieManager;
        this.loginStateBindingService = loginStateBindingService;
        this.objectMapper = objectMapper;
        this.appProperties = appProperties;
        this.accessDecisionService = accessDecisionService;
        this.applicationInstanceQueryService = applicationInstanceQueryService;
        this.loginFailureService = loginFailureService;
        this.auditRecorder = auditRecorder;
        this.fileStorageService = fileStorageService;
    }

    /**
     * 创建登录态：携带 sp_code 时解密并解析目标应用、缓存回跳载荷；
     * 未携带授权上下文时明确失败，禁止无上下文直接打开登录页。命中已有登录会话时绑定会话并直接推进状态机。
     */
    @Override
    public LoginInitResult initLoginState(String spCode, HttpServletRequest request, HttpServletResponse response) {
        if (spCode != null && !spCode.isBlank()) {
            // 带 sp_code 表示由某个 SP 发起登录：先验明载荷，再按 applicationId 找目标应用。
            SpCodePayload payload = spCodeCipher.decrypt(spCode);
            ApplicationPluginInstanceView application = applicationRegistry
                    .findByApplicationPluginInstanceId(payload.getApplicationPluginInstanceId())
                    .orElseThrow(() -> new BusinessException(ApplicationInstanceErrors.APP_NOT_FOUND,
                            "Application not found: " + payload.getApplicationPluginInstanceId()));
            return createLoginState(application, payload, request, response);
        }

        // 无授权上下文直接建态会绕开应用解析与回跳登记，必须失败而不是回退到任何应用。
        throw new BusinessException(ApplicationInstanceErrors.APP_NOT_FOUND,
                "Application context required: login must start from an application authorization request");
    }

    /**
     * 由通用应用授权入口创建登录态：应用与授权参数已由应用插件解析完成，
     * 宿主只负责持久化回跳上下文与推进已有会话。
     */
    @Override
    public LoginInitResult initLoginState(ApplicationPluginInstanceView application,
                                          ParsedAuthorizationRequest authorizeRequest,
                                          HttpServletRequest request,
                                          HttpServletResponse response) {
        SpCodePayload payload = new SpCodePayload();
        payload.setSpRedirectUrl(authorizeRequest.redirectUri());
        payload.setApplicationPluginInstanceId(application.applicationPluginInstanceId());
        payload.setHttpMethod(authorizeRequest.httpMethod());
        payload.setParameters(authorizeRequest.parameters());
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
        loginState.setApplicationPluginInstanceId(application.applicationPluginInstanceId());
        loginState.setApplicationName(application.name());
        loginState.setSpCodePayload(spCodePayloadJson);
        // 第二步要求在建态时一次快照：流程内不再实时查询应用记录，
        // 避免管理员中途改开关导致同一登录前后半段适用不同策略而无从追溯。
        loginState.setRequireSecondAuth(resolveRequireSecondAuth(application.applicationPluginInstanceId()));
        loginState.setAuthEpoch(0);
        loginState.setCreatedAt(now);
        loginState.setExpiresAt(now + appProperties.getLoginStateTtlSeconds());

        String sessionIdToWrite = null;
        LoginSession reusedSession = null;
        // 检查已有会话（SSO 复用）：只有 cookie 中的会话仍存在且未被撤销时，才绑定到该会话。
        String existingSessionId = sessionCookieManager.readSessionId(request);
        if (existingSessionId != null) {
            Optional<CacheEntry<LoginSession>> sessionOpt = loginSessionStore.findById(existingSessionId);
            if (sessionOpt.isPresent()) {
                LoginSession existingSession = sessionOpt.get().value();
                reusedSession = existingSession;
                loginState.setBindSessionId(existingSessionId);
                loginState.setUserId(existingSession.getUserId());

                // 复用会话也要经过状态机，由它刷新会话时间并返回需要写回的会话 ID。
                LoginFlowEngine engine = new LoginFlowEngine(loginState, loginSessionStore,
                        userDirectory, request, appProperties.getSessionTtlSeconds());
                LoginStage newStage = engine.next(LoginStage.WAIT_STEP1_AUTHN);
                loginState.setStage(newStage);
                sessionIdToWrite = engine.getSessionIdToWrite();
            }
        }

        // 先保存登录态并绑定浏览器，再写会话 Cookie；保存失败时不能把会话 Cookie 发给客户端。
        loginStateStore.save(loginState);
        loginStateBindingService.bind(loginState, response);
        if (sessionIdToWrite != null) {
            sessionCookieManager.writeSessionCookie(response, sessionIdToWrite);
        }
        if (reusedSession != null) {
            recordAuthnEvent(AuditCategory.AUTHN, AuditActions.AUTHN_SESSION_REUSED, AuditOutcome.SUCCESS,
                    loginState, reusedSession.getUserId(), null, null, request);
        }
        return new LoginInitResult(loginState.getLoginStateId(), LoginSteps.fromLoginState(loginState));
    }

    /** 只读返回当前登录步骤快照。 */
    @Override
    public LoginSteps querySteps(LoginStateContext context) {
        return LoginSteps.fromLoginState(context.state());
    }

    /** 仅 WAIT_STEP2_AUTHN 阶段可用：回到第一步并清空认证中间字段（含 require2Fa、改密标记）。 */
    @Override
    public LoginSteps undoStep1Authn(LoginStateContext context, HttpServletRequest request) {
        LoginState loginState = context.state();
        // 撤销只允许发生在已进入第二步认证时；其他阶段没有可回退的第一步结果。
        if (loginState.getStage() != LoginStage.WAIT_STEP2_AUTHN) {
            throw new BusinessException(LoginErrors.STAGE_NOT_ALLOWED, "Can only undo from WAIT_STEP2_AUTHN");
        }
        Long previousUserId = loginState.getUserId();
        // 清空前先留住第一步来源，否则撤销事件在字段清空后无从得知被撤销的是哪个认证源。
        String previousStep1SourceId = loginState.getStep1AuthnSourceId();
        loginState.setStage(LoginStage.WAIT_STEP1_AUTHN);
        // 清除第一步与第二步认证结果、用户身份以及相关标记，防止后续流程误用旧结果。
        loginState.setStep1AuthnSourceId(null);
        loginState.setStep2AuthnSourceId(null);
        loginState.setRequire2Fa(false);
        loginState.setRequireStep2Authns(null);
        loginState.setRequireSetPassword(false);
        loginState.setRequireSetPasswordReason(null);
        loginState.setUserId(null);
        // 清除与既有登录会话的绑定：step-up 场景下身份来自旧会话，
        // 若保留绑定，用户回退后以另一账号完成第一步时，完成阶段会把新身份
        // 追加到旧会话上造成串会话，必须在回退时切断这条复用关系。
        loginState.setBindSessionId(null);
        // 递增认证轮次，使 undo 前创建的旧轨迹失效。
        loginState.setAuthEpoch(loginState.getAuthEpoch() + 1);
        // 白名单也清空，下一次 list_first_authns 会按最新认证源配置重新生成。
        loginState.setRequireStep1Authns(null);
        if (!loginStateStore.replace(loginState, context.revision())) {
            throw new BusinessException(LoginErrors.STAGE_NOT_ALLOWED);
        }
        recordAuthnEvent(AuditCategory.AUTHN, AuditActions.AUTHN_STEP1_UNDONE, AuditOutcome.SUCCESS,
                loginState, previousUserId, null, null, previousStep1SourceId, request);
        return LoginSteps.fromLoginState(loginState);
    }

    /** 仅 WAIT_STEP1_AUTHN 阶段可用：返回启用且支持第一步认证的认证源，并把 UUID 列表写入登录态白名单。 */
    @Override
    public ListAuthResult listFirstAuthns(LoginStateContext context) {
        LoginState loginState = context.state();
        if (loginState.getStage() != LoginStage.WAIT_STEP1_AUTHN) {
            throw new BusinessException(LoginErrors.STAGE_NOT_ALLOWED, "list_first_authns requires WAIT_STEP1_AUTHN");
        }
        List<AuthenticationPluginInstanceBo> instances = instanceQueryService.listEnabled();
        List<AuthInfoResp> items = new ArrayList<>();
        List<String> uuids = new ArrayList<>();

        for (AuthenticationPluginInstanceBo auth : instances) {
            Optional<AuthenticationPlugin> pluginOpt = pluginRegistry.findByAuthenticationPluginId(auth.getAuthenticationPluginId());
            // 停用、插件未注册或不支持第一步认证的源不展示；按应用过滤的收窄点见 isSelectableForApplication。
            if (!isSelectableForApplication(loginState.getApplicationPluginInstanceId(), auth,
                    pluginOpt.orElse(null))) {
                continue;
            }
            AuthInfoResp dto = new AuthInfoResp(
                    auth.getName(),
                    auth.getAuthenticationPluginInstanceId(),
                    auth.getAuthenticationPluginId(),
                    pluginOpt.get().authType().name(),
                    auth.getSecurityLevel(),
                    auth.isEnabled(),
                    false);
            items.add(dto);
            // 同步收集业务标识白名单，发起认证时会再次校验，防止跳过列表直接选择认证源。
            uuids.add(auth.getAuthenticationPluginInstanceId());
        }

        // 白名单随登录态持久化；空列表表示本次没有可选认证源，也不限制具体业务标识。
        loginState.setRequireStep1Authns(uuids);
        if (!loginStateStore.replace(loginState, context.revision())) {
            // 非关键更新冲突时重读一次并重试，避免前端重复点击造成无意义失败。
            CacheEntry<LoginState> fresh = loginStateStore.findById(loginState.getLoginStateId())
                    .orElseThrow(() -> new BusinessException(LoginErrors.INVALID_LOGIN_STATE));
            fresh.value().setRequireStep1Authns(uuids);
            if (!loginStateStore.replace(fresh.value(), fresh.revision())) {
                throw new BusinessException(LoginErrors.STAGE_NOT_ALLOWED);
            }
        }
        return new ListAuthResult(5, items);
    }

    /**
     * 解析认证源有效图片（公开登录面取流）：实例已启用且插件已加载才放行；
     * 自定义图优先（文件已不可达时回退默认图），其次插件 JAR 默认图，两者皆无返回空。
     * 本方法不校验登录态阶段：登录页只需在列表渲染时按实例标识取图，图标本身是公开展示素材。
     */
    @Override
    public Optional<AuthenticationSourceIconResult> resolveAuthenticationSourceIcon(String authenticationPluginInstanceId) {
        if (authenticationPluginInstanceId == null || authenticationPluginInstanceId.isBlank()) {
            return Optional.empty();
        }
        Optional<AuthenticationPluginInstanceBo> instance = instanceQueryService
                .findByIdIncludingDisabled(authenticationPluginInstanceId)
                .filter(AuthenticationPluginInstanceBo::isEnabled);
        if (instance.isEmpty()) {
            return Optional.empty();
        }
        Optional<AuthenticationPlugin> plugin = pluginRegistry
                .findByAuthenticationPluginId(instance.get().getAuthenticationPluginId());
        if (plugin.isEmpty()) {
            return Optional.empty();
        }
        Long iconFileId = instance.get().getIconFileId();
        if (iconFileId != null) {
            Optional<AuthenticationSourceIconResult> custom = readCustomIcon(iconFileId);
            if (custom.isPresent()) {
                return custom;
            }
        }
        return readPluginDefaultIcon(plugin.get());
    }

    /** 读取实例自定义图标字节；文件不可达时返回空并回退默认图，失败只记异常类不回显内容。 */
    private Optional<AuthenticationSourceIconResult> readCustomIcon(long iconFileId) {
        try {
            Optional<StoredFileView> metadata = fileStorageService.getMetadata(iconFileId);
            if (metadata.isEmpty()) {
                return Optional.empty();
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            fileStorageService.read(iconFileId, (file, input) -> input.transferTo(out));
            return Optional.of(new AuthenticationSourceIconResult(
                    out.toByteArray(), metadata.get().contentType(), metadata.get().sha256()));
        } catch (IOException | RuntimeException e) {
            log.warn("Authentication source custom icon read ignored: exception={}", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    /** 读取插件 JAR 默认图（公共读流在共享内核 FileUtils）；资源缺失或非位图时返回空。 */
    private Optional<AuthenticationSourceIconResult> readPluginDefaultIcon(AuthenticationPlugin plugin) {
        return FileUtils.readClasspathImage(plugin.getClass(), plugin.defaultIconLocation())
                .map(image -> new AuthenticationSourceIconResult(
                        image.content(), image.contentType(), image.sha256Hex()));
    }

    /**
     * 判断认证源是否对当前登录所属应用可选。本期不做应用与认证源绑定：
     * 全部已启用且支持第一步认证的认证源对任何应用可选；后续绑定落地时在此按应用收窄。
     *
     * @param applicationPluginInstanceId 登录态所属应用实例业务标识
     * @param auth 认证源实例
     * @param plugin 对应认证插件；未注册时为空
     * @return 可选时返回 true
     */
    private boolean isSelectableForApplication(String applicationPluginInstanceId,
                                               AuthenticationPluginInstanceBo auth,
                                               AuthenticationPlugin plugin) {
        // 停用源即使有插件也不能出现在登录页；插件未注册或不支持第一步认证同样不可选。
        return auth.isEnabled() && plugin != null && plugin.supportFirstAuth();
    }

    /** 仅 WAIT_STEP1_AUTHN 阶段可用：校验认证源启用与白名单，创建 PENDING 轨迹并返回插件生成的认证入口 URL。 */
    @Override
    public BeginAuthResult beginFirstAuth(LoginStateContext context, String authenticationPluginInstanceId,
                                          String redirectUri) {
        LoginState loginState = context.state();
        if (loginState.getStage() != LoginStage.WAIT_STEP1_AUTHN) {
            throw new BusinessException(LoginErrors.STAGE_NOT_ALLOWED, "begin_first_auth requires WAIT_STEP1_AUTHN");
        }

        // 按对外认证源 ID 找配置，并确认该源仍处于启用状态。
        AuthenticationPluginInstanceBo instance = instanceQueryService.findByIdIncludingDisabled(authenticationPluginInstanceId)
                .orElseThrow(() -> new BusinessException(AuthenticationSourceErrors.AUTHENTICATION_PLUGIN_INSTANCE_NOT_FOUND,
                        "Authentication plugin instance not found: " + authenticationPluginInstanceId));
        if (!instance.isEnabled()) {
            throw new BusinessException(AuthenticationSourceErrors.AUTHENTICATION_PLUGIN_INSTANCE_DISABLED);
        }

        // 非空白名单才做限制；未调用过 list_first_authns 时不阻断直接发起认证。
        if (loginState.getRequireStep1Authns() != null
                && !loginState.getRequireStep1Authns().isEmpty()
                && !loginState.getRequireStep1Authns().contains(instance.getAuthenticationPluginInstanceId())) {
            throw new BusinessException(AuthenticationSourceErrors.AUTHENTICATION_PLUGIN_INSTANCE_NOT_IN_WHITELIST);
        }

        // 认证插件实例只是配置，实际认证行为由 authenticationPluginId 对应的插件实现。
        AuthenticationPlugin plugin = pluginRegistry.findByAuthenticationPluginId(instance.getAuthenticationPluginId())
                .orElseThrow(() -> new BusinessException(AuthenticationSourceErrors.PLUGIN_NOT_FOUND,
                        "Plugin not found: " + instance.getAuthenticationPluginId()));

        // 先创建可回调、可查询的认证轨迹，再让插件生成跳转地址或内联认证入口。
        String traceId = UUID.randomUUID().toString().replace("-", "");
        long now = Instant.now().getEpochSecond();

        AuthTrace trace = new AuthTrace();
        trace.setTraceId(traceId);
        trace.setAuthenticationPluginId(instance.getAuthenticationPluginId());
        trace.setAuthenticationPluginInstanceId(instance.getAuthenticationPluginInstanceId());
        trace.setLoginStateId(loginState.getLoginStateId());
        trace.setRedirectUri(redirectUri);
        trace.setStatus(TraceStatus.PENDING);
        trace.setAuthSuccess(false);
        trace.setAuthEpoch(loginState.getAuthEpoch());
        trace.setCreatedAt(now);
        trace.setExpiresAt(now + appProperties.getTraceTtlSeconds());
        authTraceStore.save(trace);

        String locationURL = plugin.buildAuthUrl(
                PluginParamsConverter.toAuthenticationPluginInstanceView(instance), traceId, redirectUri);
        return new BeginAuthResult(locationURL, traceId);
    }

    /** 仅 WAIT_STEP1_AUTHN 阶段可用：校验 trace 归属与成功状态、校验账号可用性，然后以登录态 CAS 推进状态机。 */
    @Override
    public FinishAuthResult finishFirstAuth(LoginStateContext context, String traceId,
                                            HttpServletRequest request, HttpServletResponse response) {
        try {
            return doFinishFirstAuth(context, traceId, request, response);
        } catch (BusinessException e) {
            // 账号拒绝发生在 userId 写入登录态之前：归属必须取轨迹身份，
            // 取登录态在全新登录时恒空、step-up 时会误记为复用会话的另一人。
            Long traceUserId = userIdFromTrace(traceId);
            recordAuthnEvent(AuditCategory.AUTHN, AuditActions.AUTHN_FIRST_FACTOR_FAILED, AuditOutcome.FAILURE,
                    context.state(), traceUserId, traceId, e.getCode(), request);
            recordAccountRejected(context.state(), traceUserId, traceId, e.getCode(), request);
            throw e;
        } catch (RuntimeException e) {
            recordAuthnEvent(AuditCategory.AUTHN, AuditActions.AUTHN_FIRST_FACTOR_FAILED, AuditOutcome.FAILURE,
                    context.state(), userIdFromTrace(traceId), traceId, "INTERNAL_ERROR", request);
            throw e;
        }
    }

    /** 第一步认证完成的实际流程；成功记录由调用边界统一补齐。 */
    private FinishAuthResult doFinishFirstAuth(LoginStateContext context, String traceId,
                                               HttpServletRequest request, HttpServletResponse response) {
        LoginState loginState = context.state();
        if (loginState.getStage() != LoginStage.WAIT_STEP1_AUTHN) {
            throw new BusinessException(LoginErrors.STAGE_NOT_ALLOWED, "finish_first_auth requires WAIT_STEP1_AUTHN");
        }

        // 轨迹不存在或已过期时统一报登录轨迹失效。
        AuthTrace trace = authTraceStore.findById(traceId)
                .map(CacheEntry::value)
                .orElseThrow(() -> new BusinessException(AuthTraceErrors.LOGIN_TRACE_ID_EXPIRED));

        // 只有回调已写入成功结果的轨迹才能进入登录流程。
        if (!trace.isAuthSuccess()) {
            throw new BusinessException(AuthenticationPluginErrors.AUTHENTICATION_FAILED);
        }

        // 防止拿其他登录态产生的成功轨迹完成当前登录。
        if (!loginState.getLoginStateId().equals(trace.getLoginStateId())) {
            throw new BusinessException(AuthTraceErrors.TRACE_NOT_MATCH_LOGIN_STATE);
        }

        // undo 后旧轨迹的 epoch 已过期，不能再用于完成当前登录。
        if (trace.getAuthEpoch() != loginState.getAuthEpoch()) {
            throw new BusinessException(AuthTraceErrors.LOGIN_TRACE_ID_EXPIRED);
        }

        // 携带预期身份的是第二步轨迹，混入第一步完成说明步骤被走错；
        // 阶段与白名单校验之外再显式拒绝，是因为白名单为空时第一步的范围校验会被跳过，
        // 不能让放行与否取决于外围条件是否齐备。
        if (trace.getExpectedUserId() != null) {
            throw new BusinessException(AuthTraceErrors.TRACE_NOT_MATCH_LOGIN_STATE);
        }

        // 认证源还必须属于当前登录态允许的第一步认证源范围。
        if (loginState.getRequireStep1Authns() != null
                && !loginState.getRequireStep1Authns().isEmpty()
                && !loginState.getRequireStep1Authns().contains(trace.getAuthenticationPluginInstanceId())) {
            throw new BusinessException(AuthenticationSourceErrors.AUTHENTICATION_PLUGIN_INSTANCE_NOT_IN_WHITELIST);
        }

        // 先确认本地账号仍可用，再提交登录态，避免账号异常时提前推进流程。
        Long traceUserId = trace.getUserId();
        if (traceUserId == null) {
            throw new BusinessException(UserErrors.USER_NOT_FOUND);
        }
        UserView account = userDirectory.findById(traceUserId)
                .orElseThrow(() -> new BusinessException(UserErrors.USER_NOT_FOUND));
        if (!account.isEnabled()) {
            throw new BusinessException(UserErrors.USER_IS_NOT_ENABLED);
        }
        if (account.isLocked()) {
            throw new BusinessException(UserErrors.USER_IS_LOCKED);
        }
        // 临时锁定兜底：跳转型来源不在插件内查锁定视图，须在完成登录前按同一口径拦截已锁定账号。
        if (loginFailureService.isTemporarilyLocked(account.getId())) {
            throw new BusinessException(UserErrors.USER_IS_LOCKED);
        }
        if (account.isArchived()) {
            throw new BusinessException(UserErrors.USER_IS_ARCHIVED);
        }

        // 把已确认的认证源与用户身份写入登录态，供状态机和结果阶段使用。
        loginState.setStep1AuthnSourceId(trace.getAuthenticationPluginInstanceId());
        loginState.setUserId(account.getId());

        // 从第一步认证继续推进：状态机按应用快照与绑定会话状态决定停留在第二步、补改密或建立会话。
        LoginFlowEngine engine = new LoginFlowEngine(loginState, loginSessionStore,
                userDirectory, request, appProperties.getSessionTtlSeconds());
        LoginStage newStage = engine.next(LoginStage.WAIT_STEP1_AUTHN);
        loginState.setStage(newStage);

        // 登录态 CAS 是唯一提交点；会话和轨迹是派生物，失败只会留下 TTL 孤儿。
        if (!loginStateStore.replace(loginState, context.revision())) {
            throw new BusinessException(LoginErrors.STAGE_NOT_ALLOWED);
        }

        // 提交成功后清理轨迹；删除失败不影响阶段与重放保护，由 TTL 兜底。
        try {
            authTraceStore.deleteById(traceId);
        } catch (RuntimeException e) {
            log.warn("Failed to delete consumed auth trace from cache: exception={}",
                    e.getClass().getSimpleName());
        }

        String sessionId = engine.getSessionIdToWrite();
        if (sessionId != null) {
            sessionCookieManager.writeSessionCookie(response, sessionId);
        }

        recordAuthnEvent(AuditCategory.AUTHN, AuditActions.AUTHN_FIRST_FACTOR_SUCCEEDED, AuditOutcome.SUCCESS,
                loginState, account.getId(), traceId, null, request);
        if (newStage == LoginStage.WAIT_CHANGE_PASSWORD) {
            recordAuthnEvent(AuditCategory.AUTHN, AuditActions.AUTHN_PASSWORD_CHANGE_REQUIRED, AuditOutcome.SUCCESS,
                    loginState, account.getId(), traceId, null, request);
        }
        if (sessionId != null) {
            recordAuthnEvent(AuditCategory.AUTHN, AuditActions.AUTHN_LOGIN_COMPLETED, AuditOutcome.SUCCESS,
                    loginState, account.getId(), traceId, null, request);
        }

        // needBind、needComplement、redirectUri 当前未启用，固定返回 false、false、null。
        return new FinishAuthResult(LoginSteps.fromLoginState(loginState), false, false, null);
    }

    /**
     * 读取应用是否要求第二步认证的快照值。
     * 调用方传入的应用视图必然已解析为启用实例，宿主记录查不到只可能来自并发改动；
     * 此时按未要求处理而不是伪造要求，是为了避免用户被卡在无可用第二步的死路上，
     * 应用在建态瞬间被停用也会在后续授权解析处自然失败，不依赖这一快照兜底。
     *
     * @param applicationPluginInstanceId 目标应用实例业务标识
     * @return 应用要求第二步认证时返回 true
     */
    private boolean resolveRequireSecondAuth(String applicationPluginInstanceId) {
        return applicationInstanceQueryService.findEnabledByInstanceId(applicationPluginInstanceId)
                .map(ApplicationPluginInstanceBo::isRequireSecondAuth)
                .orElse(false);
    }

    /**
     * 解析第二步必须排除的第一步认证源。
     * 全新登录的第一步来源就在登录态上；SSO step-up 时第一步发生在创建原会话的那次登录，
     * 本登录态并无该字段，只能取自绑定会话记录的来源，否则同一实例会被选作第二步而失去双因子意义。
     *
     * @param loginState 当前登录态
     * @return 需排除的第一步认证源业务标识，无从得知时返回 null
     */
    private String resolveExcludedFirstSourceId(LoginState loginState) {
        if (loginState.getStep1AuthnSourceId() != null) {
            return loginState.getStep1AuthnSourceId();
        }
        if (loginState.getBindSessionId() != null) {
            return loginSessionStore.findById(loginState.getBindSessionId())
                    .map(entry -> entry.value().getFirstAuthnSourceId())
                    .orElse(null);
        }
        return null;
    }

    /**
     * 判断认证源是否对第二步可选：已启用、插件已注册且声明支持第二步，并非第一步已用实例。
     * 排除同实例是双因子的最低要求——同一认证源重复一次不构成第二种因素；
     * 是否还需排除同插件的其他实例不在本期语义内，避免过度拒绝可用验证方式。
     *
     * @param excludedFirstSourceId 第一步已用认证源业务标识，可为 null
     * @param auth                  认证源实例
     * @param plugin                对应认证插件；未注册时为空
     * @return 可选时返回 true
     */
    private boolean isSelectableSecondAuthn(String excludedFirstSourceId,
                                            AuthenticationPluginInstanceBo auth,
                                            AuthenticationPlugin plugin) {
        return auth.isEnabled() && plugin != null && plugin.supportSecondAuth()
                && !auth.getAuthenticationPluginInstanceId().equals(excludedFirstSourceId);
    }

    /** 仅 WAIT_STEP2_AUTHN 阶段可用：返回可用于第二步的认证源，并把业务标识列表写入第二步白名单。 */
    @Override
    public ListAuthResult listSecondAuthns(LoginStateContext context) {
        LoginState loginState = context.state();
        if (loginState.getStage() != LoginStage.WAIT_STEP2_AUTHN) {
            throw new BusinessException(LoginErrors.STAGE_NOT_ALLOWED, "list_second_authns requires WAIT_STEP2_AUTHN");
        }
        String excludedFirstSourceId = resolveExcludedFirstSourceId(loginState);
        List<AuthenticationPluginInstanceBo> instances = instanceQueryService.listEnabled();
        List<AuthInfoResp> items = new ArrayList<>();
        List<String> uuids = new ArrayList<>();

        for (AuthenticationPluginInstanceBo auth : instances) {
            Optional<AuthenticationPlugin> pluginOpt = pluginRegistry.findByAuthenticationPluginId(auth.getAuthenticationPluginId());
            if (!isSelectableSecondAuthn(excludedFirstSourceId, auth, pluginOpt.orElse(null))) {
                continue;
            }
            AuthInfoResp dto = new AuthInfoResp(
                    auth.getName(),
                    auth.getAuthenticationPluginInstanceId(),
                    auth.getAuthenticationPluginId(),
                    pluginOpt.get().authType().name(),
                    auth.getSecurityLevel(),
                    auth.isEnabled(),
                    false);
            items.add(dto);
            // 与第一步一致：白名单随登录态持久化，发起与完成时再次校验，防止跳过列表任意替换认证源。
            uuids.add(auth.getAuthenticationPluginInstanceId());
        }

        loginState.setRequireStep2Authns(uuids);
        if (!loginStateStore.replace(loginState, context.revision())) {
            // 非关键更新冲突时重读一次并重试，避免前端重复点击造成无意义失败（与第一步一致）。
            CacheEntry<LoginState> fresh = loginStateStore.findById(loginState.getLoginStateId())
                    .orElseThrow(() -> new BusinessException(LoginErrors.INVALID_LOGIN_STATE));
            fresh.value().setRequireStep2Authns(uuids);
            if (!loginStateStore.replace(fresh.value(), fresh.revision())) {
                throw new BusinessException(LoginErrors.STAGE_NOT_ALLOWED);
            }
        }
        return new ListAuthResult(5, items);
    }

    /** 仅 WAIT_STEP2_AUTHN 阶段可用：校验认证源与白名单，创建携带预期身份的 PENDING 轨迹并返回入口 URL。 */
    @Override
    public BeginAuthResult beginSecondAuth(LoginStateContext context, String authenticationPluginInstanceId,
                                           String redirectUri) {
        LoginState loginState = context.state();
        if (loginState.getStage() != LoginStage.WAIT_STEP2_AUTHN) {
            throw new BusinessException(LoginErrors.STAGE_NOT_ALLOWED, "begin_second_auth requires WAIT_STEP2_AUTHN");
        }

        AuthenticationPluginInstanceBo instance = instanceQueryService.findByIdIncludingDisabled(authenticationPluginInstanceId)
                .orElseThrow(() -> new BusinessException(AuthenticationSourceErrors.AUTHENTICATION_PLUGIN_INSTANCE_NOT_FOUND,
                        "Authentication plugin instance not found: " + authenticationPluginInstanceId));
        if (!instance.isEnabled()) {
            throw new BusinessException(AuthenticationSourceErrors.AUTHENTICATION_PLUGIN_INSTANCE_DISABLED);
        }

        // 第二步白名单缺失或为空一律拒绝：未经 list_second_authns 写入白名单的登录态
        // 不得任意选择第二步来源，否则白名单校验会被"跳过列表"整体绕过。
        if (loginState.getRequireStep2Authns() == null
                || loginState.getRequireStep2Authns().isEmpty()
                || !loginState.getRequireStep2Authns().contains(instance.getAuthenticationPluginInstanceId())) {
            throw new BusinessException(AuthenticationSourceErrors.AUTHENTICATION_PLUGIN_INSTANCE_NOT_IN_WHITELIST);
        }

        // 再复检排除第一步来源：白名单可能在第一步来源确定之前生成（或被外部改动），
        // 无论白名单内容如何，同一实例都不得充当第二步——同源重复不构成第二种因素。
        String excludedFirstSourceId = resolveExcludedFirstSourceId(loginState);
        if (excludedFirstSourceId != null
                && excludedFirstSourceId.equals(instance.getAuthenticationPluginInstanceId())) {
            throw new BusinessException(AuthenticationSourceErrors.AUTHENTICATION_PLUGIN_INSTANCE_NOT_IN_WHITELIST);
        }

        AuthenticationPlugin plugin = pluginRegistry.findByAuthenticationPluginId(instance.getAuthenticationPluginId())
                .orElseThrow(() -> new BusinessException(AuthenticationSourceErrors.PLUGIN_NOT_FOUND,
                        "Plugin not found: " + instance.getAuthenticationPluginId()));
        // 不支持第二步的实例对本阶段等同未被允许，复用白名单错误语义，
        // 避免为一条不可达分支新增错误码而让调用方区分"未授权"与"不支持"两种本质相同的失败。
        if (!plugin.supportSecondAuth()) {
            throw new BusinessException(AuthenticationSourceErrors.AUTHENTICATION_PLUGIN_INSTANCE_NOT_IN_WHITELIST);
        }

        String traceId = UUID.randomUUID().toString().replace("-", "");
        long now = Instant.now().getEpochSecond();

        AuthTrace trace = new AuthTrace();
        trace.setTraceId(traceId);
        trace.setAuthenticationPluginId(instance.getAuthenticationPluginId());
        trace.setAuthenticationPluginInstanceId(instance.getAuthenticationPluginInstanceId());
        trace.setLoginStateId(loginState.getLoginStateId());
        trace.setRedirectUri(redirectUri);
        trace.setStatus(TraceStatus.PENDING);
        trace.setAuthSuccess(false);
        trace.setAuthEpoch(loginState.getAuthEpoch());
        // 预期身份取登录态已认证用户（第一步完成或会话复用时写入），不在轨迹里放地址：
        // 地址是渠道语义，只应在插件发码那一刻由插件按此身份现取，宿主不解释渠道。
        trace.setExpectedUserId(loginState.getUserId());
        trace.setCreatedAt(now);
        trace.setExpiresAt(now + appProperties.getTraceTtlSeconds());
        authTraceStore.save(trace);

        String locationURL = plugin.buildAuthUrl(
                PluginParamsConverter.toAuthenticationPluginInstanceView(instance), traceId, redirectUri);
        return new BeginAuthResult(locationURL, traceId);
    }

    /** 仅 WAIT_STEP2_AUTHN 阶段可用：三方身份等式校验通过后以登录态 CAS 推进状态机。 */
    @Override
    public FinishAuthResult finishSecondAuth(LoginStateContext context, String traceId,
                                             HttpServletRequest request, HttpServletResponse response) {
        try {
            return doFinishSecondAuth(context, traceId, request, response);
        } catch (BusinessException e) {
            recordAuthnEvent(AuditCategory.AUTHN, AuditActions.AUTHN_SECOND_FACTOR_FAILED, AuditOutcome.FAILURE,
                    context.state(), context.state().getUserId(), traceId, e.getCode(), request);
            recordAccountRejected(context.state(), context.state().getUserId(), traceId, e.getCode(), request);
            throw e;
        } catch (RuntimeException e) {
            recordAuthnEvent(AuditCategory.AUTHN, AuditActions.AUTHN_SECOND_FACTOR_FAILED, AuditOutcome.FAILURE,
                    context.state(), context.state().getUserId(), traceId, "INTERNAL_ERROR", request);
            throw e;
        }
    }

    /** 第二步认证完成的实际流程；成功记录由调用边界统一补齐。 */
    private FinishAuthResult doFinishSecondAuth(LoginStateContext context, String traceId,
                                                HttpServletRequest request, HttpServletResponse response) {
        LoginState loginState = context.state();
        if (loginState.getStage() != LoginStage.WAIT_STEP2_AUTHN) {
            throw new BusinessException(LoginErrors.STAGE_NOT_ALLOWED, "finish_second_auth requires WAIT_STEP2_AUTHN");
        }

        AuthTrace trace = authTraceStore.findById(traceId)
                .map(CacheEntry::value)
                .orElseThrow(() -> new BusinessException(AuthTraceErrors.LOGIN_TRACE_ID_EXPIRED));

        if (!trace.isAuthSuccess()) {
            throw new BusinessException(AuthenticationPluginErrors.AUTHENTICATION_FAILED);
        }

        if (!loginState.getLoginStateId().equals(trace.getLoginStateId())) {
            throw new BusinessException(AuthTraceErrors.TRACE_NOT_MATCH_LOGIN_STATE);
        }

        if (trace.getAuthEpoch() != loginState.getAuthEpoch()) {
            throw new BusinessException(AuthTraceErrors.LOGIN_TRACE_ID_EXPIRED);
        }

        // 三方等式：登录态用户 == 轨迹预期身份 == 本次结果身份。
        // 这一组校验不依赖白名单是否为空——白名单存在被跳过的已知路径，
        // 若没有这层硬校验，第二步可能被任意已认证轨迹冒充完成；
        // 预期身份缺失说明轨迹并非为第二步创建，同样必须拒绝。
        if (trace.getExpectedUserId() == null
                || !trace.getExpectedUserId().equals(loginState.getUserId())) {
            throw new BusinessException(AuthTraceErrors.TRACE_NOT_MATCH_LOGIN_STATE);
        }
        if (!trace.getExpectedUserId().equals(trace.getUserId())) {
            throw new BusinessException(AuthenticationPluginErrors.AUTHENTICATION_FAILED);
        }

        // 白名单缺失或为空一律拒绝（与发起侧同一口径）：完成侧独立复检，
        // 不依赖发起侧是否被绕过，直接调用完成接口也不能绕过列表阶段的收窄。
        if (loginState.getRequireStep2Authns() == null
                || loginState.getRequireStep2Authns().isEmpty()
                || !loginState.getRequireStep2Authns().contains(trace.getAuthenticationPluginInstanceId())) {
            throw new BusinessException(AuthenticationSourceErrors.AUTHENTICATION_PLUGIN_INSTANCE_NOT_IN_WHITELIST);
        }

        // 再复检排除第一步来源（重新派生，不信白名单已排除）：第一步用过的同一实例
        // 即使出现在白名单里，也不得作为第二步完成登录。
        String excludedFirstSourceId = resolveExcludedFirstSourceId(loginState);
        if (excludedFirstSourceId != null
                && excludedFirstSourceId.equals(trace.getAuthenticationPluginInstanceId())) {
            throw new BusinessException(AuthenticationSourceErrors.AUTHENTICATION_PLUGIN_INSTANCE_NOT_IN_WHITELIST);
        }

        // 与第一步一致：提交前重查账号状态，防止两步之间账号被禁用后仍被放行完成登录。
        UserView account = userDirectory.findById(loginState.getUserId())
                .orElseThrow(() -> new BusinessException(UserErrors.USER_NOT_FOUND));
        if (!account.isEnabled()) {
            throw new BusinessException(UserErrors.USER_IS_NOT_ENABLED);
        }
        if (account.isLocked()) {
            throw new BusinessException(UserErrors.USER_IS_LOCKED);
        }
        if (account.isArchived()) {
            throw new BusinessException(UserErrors.USER_IS_ARCHIVED);
        }

        loginState.setStep2AuthnSourceId(trace.getAuthenticationPluginInstanceId());

        // 从第二步继续推进：引擎会依次判定改密阶段与会话建立，未达完成阶段时不写会话 Cookie。
        LoginFlowEngine engine = new LoginFlowEngine(loginState, loginSessionStore,
                userDirectory, request, appProperties.getSessionTtlSeconds());
        LoginStage newStage = engine.next(LoginStage.WAIT_STEP2_AUTHN);
        loginState.setStage(newStage);

        if (!loginStateStore.replace(loginState, context.revision())) {
            throw new BusinessException(LoginErrors.STAGE_NOT_ALLOWED);
        }

        try {
            authTraceStore.deleteById(traceId);
        } catch (RuntimeException e) {
            log.warn("Failed to delete consumed auth trace from cache: exception={}",
                    e.getClass().getSimpleName());
        }

        String sessionId = engine.getSessionIdToWrite();
        if (sessionId != null) {
            sessionCookieManager.writeSessionCookie(response, sessionId);
        }

        recordAuthnEvent(AuditCategory.AUTHN, AuditActions.AUTHN_SECOND_FACTOR_SUCCEEDED, AuditOutcome.SUCCESS,
                loginState, loginState.getUserId(), traceId, null, request);
        if (newStage == LoginStage.WAIT_CHANGE_PASSWORD) {
            recordAuthnEvent(AuditCategory.AUTHN, AuditActions.AUTHN_PASSWORD_CHANGE_REQUIRED, AuditOutcome.SUCCESS,
                    loginState, loginState.getUserId(), traceId, null, request);
        }
        if (sessionId != null) {
            recordAuthnEvent(AuditCategory.AUTHN, AuditActions.AUTHN_LOGIN_COMPLETED, AuditOutcome.SUCCESS,
                    loginState, loginState.getUserId(), traceId, null, request);
        }

        return new FinishAuthResult(LoginSteps.fromLoginState(loginState), false, false, null);
    }

    /** 仅 LOGIN_COMPLETE 阶段可用：按目标应用插件生成 CSRD，并把登录态 CAS 置为 FINISHED。 */
    @Override
    public FetchResultResp fetchResult(LoginStateContext context,
                                           HttpServletRequest request, HttpServletResponse response) {
        LoginState loginState = context.state();
        if (loginState.getStage() != LoginStage.LOGIN_COMPLETE) {
            throw new BusinessException(LoginErrors.STAGE_NOT_ALLOWED, "fetch_result requires LOGIN_COMPLETE");
        }

        // 按登录态记录的应用解析所属插件；应用在登录期间被停用时不允许继续签发协议凭据。
        ApplicationPluginInstanceView application = applicationRegistry
                .findByApplicationPluginInstanceId(loginState.getApplicationPluginInstanceId())
                .orElseThrow(() -> new BusinessException(ApplicationInstanceErrors.APP_NOT_FOUND));
        ApplicationPlugin plugin = applicationPluginRegistry
                .findByApplicationPluginId(application.applicationPluginId())
                .orElseThrow(() -> new BusinessException(ApplicationInstanceErrors.APPLICATION_PLUGIN_NOT_FOUND,
                        "Application plugin not found: " + application.applicationPluginId()));

        ApplicationSessionView sessionView = sessionViewFactory.from(loginState, application);
        // 准入判定须在签发之前：身份已在认证后确定，未命中拒绝且不结束登录态、不签发凭据。
        if (!accessDecisionService.canAccess(application.applicationPluginInstanceId(), sessionView.employeeNo())) {
            recordAuthnEvent(AuditCategory.APP_ACCESS, AuditActions.APP_ACCESS_DENIED, AuditOutcome.DENIED,
                    loginState, sessionView.userId(), null,
                    ApplicationInstanceErrors.APP_ACCESS_DENIED.code(), request);
            throw new BusinessException(ApplicationInstanceErrors.APP_ACCESS_DENIED,
                    "applicationPluginInstanceId: ACCESS_DENIED");
        }
        CrossSiteRedirectDirective csrd = plugin.finishAuthorization(sessionView);

        // 先生成结果再结束登录态，确保终态只在成功取得 CSRD 后提交。
        loginState.setStage(LoginStage.FINISHED);
        if (!loginStateStore.replace(loginState, context.revision())) {
            throw new BusinessException(LoginErrors.STAGE_NOT_ALLOWED);
        }
        loginStateBindingService.clear(loginState, response);

        recordAuthnEvent(AuditCategory.APP_ACCESS, AuditActions.APP_AUTHORIZATION_ISSUED, AuditOutcome.SUCCESS,
                loginState, sessionView.userId(), null, null, request);

        return new FetchResultResp(csrd);
    }

    /** 删除当前会话 cookie 对应的登录会话，并清理会话与 CSRF cookie。 */
    @Override
    public LogoutResp logout(HttpServletRequest request, HttpServletResponse response) {
        // 没有会话 cookie 时无需删除缓存记录，但仍需清理浏览器可能残留的其他 cookie。
        String sessionId = sessionCookieManager.readSessionId(request);
        Long logoutUserId = null;
        if (sessionId != null) {
            logoutUserId = loginSessionStore.findById(sessionId)
                    .map(entry -> entry.value().getUserId())
                    .orElse(null);
            loginSessionStore.deleteById(sessionId);
        }
        recordLogout(logoutUserId, request);
        sessionCookieManager.clearAllCookies(response);
        loginStateBindingService.clear(response);
        return new LogoutResp("/sp/index.html", List.of());
    }

    /** 记录认证/会话/准入事件；审计实现保证不抛出、不阻塞。 */
    private void recordAuthnEvent(AuditCategory category, String action, AuditOutcome outcome,
                                  LoginState state, Long userId, String traceId, String resultCode,
                                  HttpServletRequest request) {
        recordAuthnEvent(category, action, outcome, state, userId, traceId, resultCode,
                resolveAuthnSourceId(state, action, traceId), request);
    }

    /**
     * 按显式认证源记录事件。整体兜底：命令构造或上下文读取失败只记日志，
     * 绝不能让已提交的登录结果被审计构造异常反转。
     */
    private void recordAuthnEvent(AuditCategory category, String action, AuditOutcome outcome,
                                  LoginState state, Long userId, String traceId, String resultCode,
                                  String authnSourceInstanceId, HttpServletRequest request) {
        try {
            if (auditRecorder == null) {
                return;
            }
            AuditActorType actorType = userId == null ? AuditActorType.ANONYMOUS : AuditActorType.USER;
            String userIdText = userId == null ? null : String.valueOf(userId);
            AuditEventCommand.Builder builder = AuditEventCommand.builder()
                    .category(category)
                    .action(action)
                    .outcome(outcome)
                    .actor(actorType, userIdText, null)
                    .target("USER", userIdText, null)
                    .applicationInstanceId(state == null ? null : state.getApplicationPluginInstanceId())
                    .authnSourceInstanceId(authnSourceInstanceId)
                    .loginStateId(state == null ? null : state.getLoginStateId())
                    .traceId(traceId)
                    .resultCode(resultCode);
            AuditRequestContexts.apply(builder, request);
            auditRecorder.record(builder.build());
        } catch (Throwable e) {
            log.warn("Audit event ignored: action={}, exception={}", action, e.getClass().getSimpleName());
        }
    }

    /**
     * 按事件推导认证源实例：第一步取 step1、第二步取 step2，失败时登录态尚未写入来源，
     * 回查轨迹补齐；会话复用取绑定会话的首次认证来源。准入类事件不填，避免误归因。
     */
    private String resolveAuthnSourceId(LoginState state, String action, String traceId) {
        if (AuditActions.AUTHN_SECOND_FACTOR_SUCCEEDED.equals(action)
                || AuditActions.AUTHN_SECOND_FACTOR_FAILED.equals(action)) {
            String step2 = state == null ? null : state.getStep2AuthnSourceId();
            return step2 != null ? step2 : sourceIdFromTrace(traceId);
        }
        if (AuditActions.AUTHN_SESSION_REUSED.equals(action) && state != null
                && state.getBindSessionId() != null) {
            try {
                return loginSessionStore.findById(state.getBindSessionId())
                        .map(entry -> entry.value().getFirstAuthnSourceId())
                        .orElse(null);
            } catch (RuntimeException e) {
                log.warn("Failed to resolve reused session authn source: exception={}",
                        e.getClass().getSimpleName());
                return null;
            }
        }
        if (AuditActions.APP_ACCESS_DENIED.equals(action)
                || AuditActions.APP_AUTHORIZATION_ISSUED.equals(action)) {
            return null;
        }
        if (state != null) {
            // 登录完成/改数事件优先取最后完成的一步：仅第一步时 step2 为空自然回落 step1。
            if (state.getStep2AuthnSourceId() != null
                    && (AuditActions.AUTHN_LOGIN_COMPLETED.equals(action)
                        || AuditActions.AUTHN_PASSWORD_CHANGE_REQUIRED.equals(action))) {
                return state.getStep2AuthnSourceId();
            }
            if (state.getStep1AuthnSourceId() != null) {
                return state.getStep1AuthnSourceId();
            }
        }
        return sourceIdFromTrace(traceId);
    }

    /** 从认证轨迹回查认证源实例；轨迹已消费或不可用时返回 null，不影响原异常流程。 */
    private String sourceIdFromTrace(String traceId) {
        if (traceId == null) {
            return null;
        }
        try {
            return authTraceStore.findById(traceId)
                    .map(entry -> entry.value().getAuthenticationPluginInstanceId())
                    .orElse(null);
        } catch (RuntimeException e) {
            log.warn("Failed to resolve authn source from trace: exception={}", e.getClass().getSimpleName());
            return null;
        }
    }

    /** 从认证轨迹回查用户身份；轨迹不可用时返回 null。 */
    private Long userIdFromTrace(String traceId) {
        if (traceId == null) {
            return null;
        }
        try {
            return authTraceStore.findById(traceId)
                    .map(entry -> entry.value().getUserId())
                    .orElse(null);
        } catch (RuntimeException e) {
            log.warn("Failed to resolve user from trace: exception={}", e.getClass().getSimpleName());
            return null;
        }
    }

    /** 账号状态拒绝额外记一条 SESSION 事件，便于按账号维度审计。 */
    private void recordAccountRejected(LoginState state, Long userId, String traceId, String resultCode,
                                       HttpServletRequest request) {
        if (state == null || resultCode == null) {
            return;
        }
        boolean rejected = UserErrors.USER_IS_NOT_ENABLED.code().equals(resultCode)
                || UserErrors.USER_IS_LOCKED.code().equals(resultCode)
                || UserErrors.USER_IS_ARCHIVED.code().equals(resultCode);
        if (!rejected) {
            return;
        }
        recordAuthnEvent(AuditCategory.SESSION, AuditActions.SESSION_ACCOUNT_REJECTED, AuditOutcome.DENIED,
                state, userId, traceId, resultCode, request);
    }

    /** 记录登出；没有可用会话时只记匿名事件。整体兜底，审计构造失败不改变登出结果。 */
    private void recordLogout(Long userId, HttpServletRequest request) {
        try {
            if (auditRecorder == null) {
                return;
            }
            String userIdText = userId == null ? null : String.valueOf(userId);
            AuditEventCommand.Builder builder = AuditEventCommand.builder()
                    .category(AuditCategory.AUTHN)
                    .action(AuditActions.AUTHN_LOGOUT)
                    .outcome(AuditOutcome.SUCCESS)
                    .actor(userId == null ? AuditActorType.ANONYMOUS : AuditActorType.USER, userIdText, null)
                    .target("USER", userIdText, null);
            AuditRequestContexts.apply(builder, request);
            auditRecorder.record(builder.build());
        } catch (Throwable e) {
            log.warn("Audit logout event ignored: exception={}", e.getClass().getSimpleName());
        }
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
