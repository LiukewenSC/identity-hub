package com.cu.identityhub.kernel.application.service;

import com.cu.identityhub.plugin.application.core.ApplicationPlugin;
import com.cu.identityhub.plugin.application.core.ApplicationPluginRegistry;
import com.cu.identityhub.plugin.application.core.host.ApplicationRegistry;
import com.cu.identityhub.plugin.application.core.model.CrossSiteRedirectDirective;
import com.cu.identityhub.plugin.application.core.model.LogoutAction;
import com.cu.identityhub.plugin.application.core.model.LogoutSessionView;
import com.cu.identityhub.plugin.application.core.model.ParsedLogoutRequest;
import com.cu.identityhub.core.cache.CacheEntry;
import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.host.application.error.ApplicationInstanceErrors;
import com.cu.identityhub.kernel.application.store.LogoutConfirmationStore;
import com.cu.identityhub.kernel.login.domain.LoginSession;
import com.cu.identityhub.kernel.login.service.LoginService;
import com.cu.identityhub.kernel.login.store.LoginSessionStore;
import com.cu.identityhub.kernel.web.security.SessionCookieManager;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import com.cu.identityhub.kernel.application.web.CrossSiteRedirectDirectiveWriter;

/**
 * 通用应用登出编排：按插件标识分发登出请求，插件校验并给出处置结论，宿主执行终止与离场。
 *
 * <p>本类只认识应用插件契约与宿主会话事实，不认识 hint、LogoutRequest 等协议字段；
 * 与 {@link ApplicationAuthorizationService} 对称：插件决定"如何处置"，宿主管"会话与浏览器响应"。</p>
 *
 * <p>确认事实只能由服务端签发的 {@link LogoutConfirmationStore} 一次性令牌产生：
 * 客户端提交的字面确认标记（{@code __logout_confirmed=true}）一律剥离且永不计为确认，
 * 令牌绑定当前会话与本次登出参数摘要，消费时以 getAndDelete 原子校验。</p>
 *
 * @author kewen
 * @since 2026-12-12
 */
@Service
public class ApplicationLogoutService {

    /** 宿主私有字面标记：仅为兼容旧确认页字段而剥离，值永远不产生已确认事实。 */
    private static final String CONFIRM_MARKER = "__logout_confirmed";

    /** 服务端签发的一次性确认令牌参数名：确认页表单回带，宿主在交给插件前剥离。 */
    public static final String CONFIRMATION_TOKEN_PARAMETER = "__logout_confirmation_token";

    /** CSRF 双提交参数名：确认提交由 CsrfFilter 校验，校验后从协议参数中剥离。 */
    private static final String CSRF_TOKEN_PARAMETER = "__csrf_token";

    /** 应用插件注册表。 */
    private final ApplicationPluginRegistry applicationPluginRegistry;

    /** 通用应用注册表（透传给插件解析目标应用）。 */
    private final ApplicationRegistry applicationRegistry;

    /** 登录流程服务（终止会话的唯一执行者）。 */
    private final LoginService loginService;

    /** 登录会话存储（组装会话视图用）。 */
    private final LoginSessionStore loginSessionStore;

    /** 会话 Cookie 读写器（读取当前会话标识与 CSRF 令牌用）。 */
    private final SessionCookieManager sessionCookieManager;

    /** 登出确认令牌 Store（签发与一次性消费）。 */
    private final LogoutConfirmationStore confirmationStore;

    /**
     * 构造登出编排服务。
     *
     * @param applicationPluginRegistry 应用插件注册表
     * @param applicationRegistry       通用应用注册表
     * @param loginService              登录流程服务
     * @param loginSessionStore         登录会话存储
     * @param sessionCookieManager      会话 Cookie 读写器
     * @param confirmationStore         登出确认令牌 Store
     */
    public ApplicationLogoutService(ApplicationPluginRegistry applicationPluginRegistry,
                                    ApplicationRegistry applicationRegistry,
                                    LoginService loginService,
                                    LoginSessionStore loginSessionStore,
                                    SessionCookieManager sessionCookieManager,
                                    LogoutConfirmationStore confirmationStore) {
        this.applicationPluginRegistry = applicationPluginRegistry;
        this.applicationRegistry = applicationRegistry;
        this.loginService = loginService;
        this.loginSessionStore = loginSessionStore;
        this.sessionCookieManager = sessionCookieManager;
        this.confirmationStore = confirmationStore;
    }

    /**
     * 处理一次应用登出请求：插件校验并决策，宿主按结论确认或终止并离场。
     *
     * @param applicationPluginId 路径中的插件标识
     * @param request             HTTP 请求（参数与会话 Cookie 均来自浏览器）
     * @param response            HTTP 响应（确认页、重定向或已登出页写回此处）
     * @throws IOException 写回浏览器响应失败时抛出
     * @throws BusinessException 应用插件未注册时抛出
     */
    public void logout(String applicationPluginId,
                       HttpServletRequest request,
                       HttpServletResponse response) throws IOException {
        // 1. 读取 query/form 参数，并剥离全部宿主私有参数：字面确认标记、确认令牌与
        //    CSRF 双提交参数都不进入协议参数表。字面标记的值直接丢弃、永不计为确认；
        //    只有能被服务端 Store 一次性消费的随机令牌才能产生已确认事实。
        Map<String, String> parameters = requestParameters(request);
        String submittedToken = parameters.remove(CONFIRMATION_TOKEN_PARAMETER);
        parameters.remove(CONFIRM_MARKER);
        parameters.remove(CSRF_TOKEN_PARAMETER);

        // 2. 按路径中的插件标识取插件，未注册直接拒绝，不回退到其他插件、不动当前会话。
        ApplicationPlugin plugin = applicationPluginRegistry.findByApplicationPluginId(applicationPluginId)
                .orElseThrow(() -> new BusinessException(ApplicationInstanceErrors.APPLICATION_PLUGIN_NOT_FOUND,
                        "Application plugin not found: " + applicationPluginId));

        // 3. 组装会话事实并消费确认令牌：令牌绑定会话与参数摘要，任一不一致都按未确认，
        //    且令牌在消费时已被删除，篡改参数后无法用同一令牌重试。
        SessionFacts facts = sessionFacts(request);
        String parametersHash = hashParameters(parameters);
        boolean confirmed = submittedToken != null
                && confirmationStore.consume(submittedToken, facts.sessionId(), parametersHash);
        LogoutSessionView sessionView = sessionView(request, facts, confirmed);

        // 4. 交插件校验并决策。插件不支持登出时抛契约异常，未覆盖方法统一拒绝且会话不动（见默认实现）。
        ParsedLogoutRequest parsed = plugin.parseLogoutRequest(applicationRegistry, parameters, sessionView);

        // 5. 需要确认且用户还没确认：只呈现确认页（签发新的一次性令牌），先不终止。
        //    若用户已用服务端令牌确认（confirmed=true），即使插件仍返回先确认也继续向下终止，
        //    否则确认往返会无限循环；归属与回跳合法性已由插件在本轮重新校验过。
        if (parsed.action() == LogoutAction.REQUIRE_CONFIRMATION && !confirmed) {
            writeConfirmationPage(response, request, parameters, facts.sessionId(), parametersHash);
            return;
        }

        // 6. 终止会话：删会话记录并清会话/CSRF Cookie，全部复用登录服务既有登出逻辑，
        //    其 LogoutResp 是旧登录页契约（含已废弃演示页地址），在本入口只取副作用丢弃返回值。
        loginService.logout(request, response);

        // 7. 离场：插件给了回跳指令就按指令写出（GET 拼参数/POST 表单，与登录回跳同一写出器）；
        //    没有指令则停在 OP 的已登出页，不猜测任何默认跳转目标。
        CrossSiteRedirectDirective redirect = parsed.redirectAfterLogout();
        if (redirect != null) {
            CrossSiteRedirectDirectiveWriter.write(response, redirect);
        } else {
            writeLoggedOutPage(response);
        }
    }

    /** 读取当前会话事实：Cookie 在但会话已失效时按无会话处理。 */
    private SessionFacts sessionFacts(HttpServletRequest request) {
        // Cookie 在但会话已失效时按"无会话"交付，插件据此走幂等路径，
        // 而不是把失效会话当成当前用户。
        String cookieSessionId = sessionCookieManager.readSessionId(request);
        if (cookieSessionId == null) {
            return new SessionFacts(null, null);
        }
        Optional<CacheEntry<LoginSession>> found = loginSessionStore.findById(cookieSessionId);
        if (found.isEmpty()) {
            return new SessionFacts(null, null);
        }
        LoginSession session = found.get().value();
        return new SessionFacts(session.getUserId(), session.getSessionId());
    }

    /** 组装插件决策所需的会话事实视图。 */
    private LogoutSessionView sessionView(HttpServletRequest request, SessionFacts facts, boolean confirmed) {
        // issuer 与 discovery 同源推导，保证插件校验的签发方与对外发布一致；
        // 请求方法原样交付（SAML 据此区分 Redirect/POST 绑定解码）。
        String issuer = ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();
        return new LogoutSessionView(facts.userId(), facts.sessionId(), issuer,
                request.getMethod(), confirmed);
    }

    /** 读取 query 与 form 参数，同名参数取第一个值（与授权入口读取规则一致）。 */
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

    /**
     * 计算登出参数摘要：按参数名排序后以长度前缀拼接，避免分隔符注入伪造同摘要；
     * 只摘要不保存参数明文，绑定校验时用同一算法对提交参数重算。
     */
    private String hashParameters(Map<String, String> parameters) {
        StringBuilder canonical = new StringBuilder();
        for (Map.Entry<String, String> entry : new TreeMap<>(parameters).entrySet()) {
            canonical.append(entry.getKey().length()).append(':').append(entry.getKey())
                    .append(entry.getValue().length()).append(':').append(entry.getValue());
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(canonical.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    /**
     * 输出确认页：表单 POST 回同一统一入口，隐藏字段回传本单次请求参数并附服务端签发
     * 的一次性确认令牌；表单 action 携带双提交 CSRF 参数（与前端既有机制一致），
     * 使确认提交必须过 CsrfFilter 而非像到达请求一样豁免。参数值全部做 HTML 转义；
     * 页面不回显任何参数明文文本节点，避免反射型内容注入。
     */
    private void writeConfirmationPage(HttpServletResponse response, HttpServletRequest request,
                                       Map<String, String> parameters,
                                       String sessionId, String parametersHash) throws IOException {
        String confirmationToken = confirmationStore.issue(sessionId, parametersHash);
        // CSRF Cookie 缺失只可能是到达的 RP 请求从未访问过登录页：此时补发一枚，
        // 否则同源确认提交将永远过不了双提交校验，等同把确认页做成死路。
        String csrfToken = sessionCookieManager.readCsrfToken(request);
        if (csrfToken == null || csrfToken.isBlank()) {
            csrfToken = UUID.randomUUID().toString();
            sessionCookieManager.writeCsrfCookie(response, csrfToken);
        }
        String action = request.getRequestURI()
                + (request.getRequestURI().contains("?") ? "&" : "?")
                + CSRF_TOKEN_PARAMETER + "=" + csrfToken;
        StringBuilder html = new StringBuilder(512);
        html.append("<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"UTF-8\">")
                .append("<title>确认登出</title></head><body>")
                .append("<p>是否退出 identity-hub 登录会话？</p>")
                .append("<form method=\"post\" action=\"")
                .append(HtmlUtils.htmlEscape(action))
                .append("\">");
        for (Map.Entry<String, String> parameter : parameters.entrySet()) {
            html.append("<input type=\"hidden\" name=\"")
                    .append(HtmlUtils.htmlEscape(parameter.getKey()))
                    .append("\" value=\"")
                    .append(HtmlUtils.htmlEscape(parameter.getValue()))
                    .append("\">");
        }
        html.append("<input type=\"hidden\" name=\"").append(CONFIRMATION_TOKEN_PARAMETER)
                .append("\" value=\"").append(HtmlUtils.htmlEscape(confirmationToken)).append("\">")
                .append("<button type=\"submit\">确认退出</button></form></body></html>");
        response.setStatus(HttpServletResponse.SC_OK);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("text/html;charset=UTF-8");
        response.getWriter().write(html.toString());
    }

    /** 输出已登出页：终止完成且无回跳指令时的停留页，不引用外部资源、不回显参数。 */
    private void writeLoggedOutPage(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_OK);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("text/html;charset=UTF-8");
        response.getWriter().write("<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"UTF-8\">"
                + "<title>已退出</title></head><body><p>已退出登录。</p></body></html>");
    }

    /**
     * 当前会话事实快照。
     *
     * @param userId    当前登录用户数字 ID，无会话时为空
     * @param sessionId 当前登录会话标识，无会话时为空
     */
    private record SessionFacts(Long userId, String sessionId) {
    }
}
