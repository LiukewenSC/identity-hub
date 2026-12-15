package com.cu.identityhub.kernel.application.service;

import com.cu.identityhub.kernel.application.web.CrossSiteRedirectDirectiveWriter;

import com.cu.identityhub.plugin.application.core.ApplicationPlugin;
import com.cu.identityhub.plugin.application.core.ApplicationPluginRegistry;
import com.cu.identityhub.plugin.application.core.host.ApplicationRegistry;
import com.cu.identityhub.plugin.application.core.model.ParsedAuthorizationRequest;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.core.model.ApplicationSessionView;
import com.cu.identityhub.plugin.application.core.model.CrossSiteRedirectDirective;
import com.cu.identityhub.core.cache.CacheEntry;
import com.cu.identityhub.host.application.ApplicationAccessDecisionService;
import com.cu.identityhub.host.audit.AuditActions;
import com.cu.identityhub.host.audit.AuditActorType;
import com.cu.identityhub.host.audit.AuditCategory;
import com.cu.identityhub.host.audit.AuditEventCommand;
import com.cu.identityhub.host.audit.AuditOutcome;
import com.cu.identityhub.host.audit.AuditRecorder;
import com.cu.identityhub.kernel.audit.AuditRequestContexts;
import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.kernel.login.domain.LoginStage;
import com.cu.identityhub.kernel.login.domain.LoginState;
import com.cu.identityhub.kernel.login.service.LoginInitResult;
import com.cu.identityhub.kernel.login.service.LoginService;
import com.cu.identityhub.kernel.login.service.LoginStateBindingService;
import com.cu.identityhub.kernel.login.store.LoginStateStore;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import com.cu.identityhub.host.application.error.ApplicationInstanceErrors;
import com.cu.identityhub.kernel.login.error.LoginErrors;

/**
 * 通用应用授权编排：按插件标识分发授权请求，创建登录态，
 * 并在已有登录会话时直接调用插件生成 CSRD。
 *
 * <p>本类只认识应用插件契约，不认识 client_id、response_type、nonce 等协议字段。</p>
 *
 * @author kewen
 * @since 2026-12-07
 */
@Service
public class ApplicationAuthorizationService {

    /** 诊断日志；审计构造失败只记异常类，不改变授权结果。 */
    private static final Logger log = LoggerFactory.getLogger(ApplicationAuthorizationService.class);

    /** 应用插件注册表。 */
    private final ApplicationPluginRegistry applicationPluginRegistry;

    /** 通用应用注册表。 */
    private final ApplicationRegistry applicationRegistry;

    /** 登录流程服务。 */
    private final LoginService loginService;

    /** 登录态缓存 Store。 */
    private final LoginStateStore loginStateStore;

    /** 登录会话视图工厂。 */
    private final ApplicationSessionViewFactory sessionViewFactory;

    /** 登录态浏览器绑定服务。 */
    private final LoginStateBindingService loginStateBindingService;

    /** 应用准入判定服务（规则在应用域，本类只编排调用）。 */
    private final ApplicationAccessDecisionService accessDecisionService;

    /** 审计记录入口；快速路径的准入拒绝与签发同样必须落审计，与完整登录路径口径一致。 */
    private final AuditRecorder auditRecorder;

    public ApplicationAuthorizationService(ApplicationPluginRegistry applicationPluginRegistry,
                                           ApplicationRegistry applicationRegistry,
                                           LoginService loginService,
                                           LoginStateStore loginStateStore,
                                           ApplicationSessionViewFactory sessionViewFactory,
                                           LoginStateBindingService loginStateBindingService,
                                           ApplicationAccessDecisionService accessDecisionService,
                                           AuditRecorder auditRecorder) {
        this.applicationPluginRegistry = applicationPluginRegistry;
        this.applicationRegistry = applicationRegistry;
        this.loginService = loginService;
        this.loginStateStore = loginStateStore;
        this.sessionViewFactory = sessionViewFactory;
        this.loginStateBindingService = loginStateBindingService;
        this.accessDecisionService = accessDecisionService;
        this.auditRecorder = auditRecorder;
    }

    /**
     * 处理一次应用授权请求：插件解析应用与参数，宿主创建登录态；
     * 若状态机已推进到 LOGIN_COMPLETE，则直接生成 CSRD 并把登录态置为 FINISHED。
     *
     * @throws IOException 写回浏览器响应失败时抛出
     * @throws BusinessException 应用未注册、授权参数非法或登录态 CAS 失败时抛出
     */
    public void authorize(String applicationPluginId,
                          HttpServletRequest request,
                          HttpServletResponse response) throws IOException {
        // 1. 读取 query/form 参数；宿主不解释任何协议字段。
        Map<String, String> parameters = requestParameters(request);

        // 2. 按路径中的插件标识取插件，未注册直接拒绝。
        ApplicationPlugin plugin = applicationPluginRegistry.findByApplicationPluginId(applicationPluginId)
                .orElseThrow(() -> new BusinessException(ApplicationInstanceErrors.APPLICATION_PLUGIN_NOT_FOUND,
                        "Application plugin not found: " + applicationPluginId));

        // 3. 由插件描述如何从请求中定位应用（OAuth2/OIDC 用 client_id）。
        ApplicationPluginInstanceView application = plugin.resolveApplication(applicationRegistry, parameters)
                .orElseThrow(() -> new BusinessException(ApplicationInstanceErrors.APP_NOT_FOUND,
                        "Application not found for plugin: " + applicationPluginId));

        // 4. 插件校验 response_type/redirect_uri/nonce 等协议参数。
        ParsedAuthorizationRequest authorizeRequest = plugin.parseAuthorizationRequest(application, parameters);

        // 5. 宿主创建登录态；已有会话时状态机会直接推进到 LOGIN_COMPLETE。
        LoginInitResult initResult = loginService.initLoginState(application, authorizeRequest, request, response);

        // 6. 未完成认证时回到登录页，由前端继续驱动认证源。
        if (!LoginStage.isComplete(initResult.getCurrentSteps().getStage())) {
            response.sendRedirect("/frontend/login/#/login?loginStateId=" + initResult.getLoginStateId());
            return;
        }

        // 7. 已有会话快速路径：重新加载登录态与应用，确保应用未被停用或删除。
        CacheEntry<LoginState> entry = loginStateStore.findById(initResult.getLoginStateId())
                .orElseThrow(() -> new BusinessException(LoginErrors.INVALID_LOGIN_STATE));
        LoginState loginState = entry.value();
        ApplicationPluginInstanceView currentApplication = applicationRegistry
                .findByApplicationPluginInstanceId(loginState.getApplicationPluginInstanceId())
                .orElseThrow(() -> new BusinessException(ApplicationInstanceErrors.APP_NOT_FOUND));

        // 8. 准入判定须在签发之前：已有会话身份已知，未命中直接拒绝且不改登录态终态。
        ApplicationSessionView sessionView = sessionViewFactory.from(loginState, currentApplication);
        requireAccess(loginState, sessionView, request);

        // 9. 插件签发协议凭据并生成 CSRD；登录态以 CAS 一次性结束。
        CrossSiteRedirectDirective csrd = plugin.finishAuthorization(sessionView);
        loginState.setStage(LoginStage.FINISHED);
        if (!loginStateStore.replace(loginState, entry.revision())) {
            throw new BusinessException(LoginErrors.STAGE_NOT_ALLOWED);
        }
        // 快速路径同样要清理浏览器绑定，避免 Cookie 与绑定缓存残留到 TTL。
        loginStateBindingService.clear(loginState, response);
        recordAccessEvent(AuditActions.APP_AUTHORIZATION_ISSUED, AuditOutcome.SUCCESS,
                loginState, sessionView, null, request);
        CrossSiteRedirectDirectiveWriter.write(response, csrd);
    }

    /** 准入守卫：判定未命中先记拒绝审计再抛 APP_ACCESS_DENIED，绝不进入插件签发。 */
    private void requireAccess(LoginState loginState, ApplicationSessionView sessionView,
                               HttpServletRequest request) {
        if (!accessDecisionService.canAccess(
                sessionView.applicationPluginInstance().applicationPluginInstanceId(),
                sessionView.employeeNo())) {
            recordAccessEvent(AuditActions.APP_ACCESS_DENIED, AuditOutcome.DENIED,
                    loginState, sessionView, ApplicationInstanceErrors.APP_ACCESS_DENIED.code(), request);
            throw new BusinessException(ApplicationInstanceErrors.APP_ACCESS_DENIED,
                    "applicationPluginInstanceId: ACCESS_DENIED");
        }
    }

    /** 记录快速路径准入事件；构造与投递失败只记日志，绝不改变授权或拒绝结果。 */
    private void recordAccessEvent(String action, AuditOutcome outcome, LoginState loginState,
                                   ApplicationSessionView sessionView, String resultCode,
                                   HttpServletRequest request) {
        try {
            if (auditRecorder == null) {
                return;
            }
            String userIdText = String.valueOf(sessionView.userId());
            AuditEventCommand.Builder builder = AuditEventCommand.builder()
                    .category(AuditCategory.APP_ACCESS)
                    .action(action)
                    .outcome(outcome)
                    .actor(AuditActorType.USER, userIdText, null)
                    .target("USER", userIdText, null)
                    .applicationInstanceId(
                            sessionView.applicationPluginInstance().applicationPluginInstanceId())
                    .loginStateId(loginState.getLoginStateId())
                    .resultCode(resultCode);
            AuditRequestContexts.apply(builder, request);
            auditRecorder.record(builder.build());
        } catch (Throwable e) {
            log.warn("Audit access event ignored: action={}, exception={}", action,
                    e.getClass().getSimpleName());
        }
    }

    /** 读取 query 与 form 参数，同名参数取第一个值。 */
    private Map<String, String> requestParameters(HttpServletRequest request) {
        Map<String, String> parameters = new LinkedHashMap<>();
        for (Map.Entry<String, String[]> entry : request.getParameterMap().entrySet()) {
            String[] values = entry.getValue();
            if (values != null && values.length > 0 && values[0] != null) {
                parameters.put(entry.getKey(), values[0]);
            }
        }
        return parameters;
    }
}
