package com.cu.identityhub.kernel.application.service;

import com.cu.identityhub.plugin.application.core.ApplicationPlugin;
import com.cu.identityhub.plugin.application.core.ApplicationPluginRegistry;
import com.cu.identityhub.plugin.application.core.host.ApplicationRegistry;
import com.cu.identityhub.plugin.application.core.model.CrossSiteRedirectDirective;
import com.cu.identityhub.plugin.application.core.model.LogoutAction;
import com.cu.identityhub.plugin.application.core.model.LogoutSessionView;
import com.cu.identityhub.plugin.application.core.model.ParsedLogoutRequest;
import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.host.application.error.ApplicationInstanceErrors;
import com.cu.identityhub.kernel.login.domain.LoginSession;
import com.cu.identityhub.kernel.login.service.LoginService;
import com.cu.identityhub.kernel.login.store.LoginSessionStore;
import com.cu.identityhub.kernel.web.security.SessionCookieManager;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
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
 * @author kewen
 * @since 2026-12-12
 */
@Service
public class ApplicationLogoutService {

    /** 宿主私有确认标记：确认页表单提交时回带，宿主在交给插件前剥离，不进入协议参数表。 */
    private static final String CONFIRM_MARKER = "__logout_confirmed";

    /** 应用插件注册表。 */
    private final ApplicationPluginRegistry applicationPluginRegistry;

    /** 通用应用注册表（透传给插件解析目标应用）。 */
    private final ApplicationRegistry applicationRegistry;

    /** 登录流程服务（终止会话的唯一执行者）。 */
    private final LoginService loginService;

    /** 登录会话存储（组装会话视图用）。 */
    private final LoginSessionStore loginSessionStore;

    /** 会话 Cookie 读写器（读取当前会话标识用）。 */
    private final SessionCookieManager sessionCookieManager;

    /**
     * 构造登出编排服务。
     *
     * @param applicationPluginRegistry 应用插件注册表
     * @param applicationRegistry       通用应用注册表
     * @param loginService              登录流程服务
     * @param loginSessionStore         登录会话存储
     * @param sessionCookieManager      会话 Cookie 读写器
     */
    public ApplicationLogoutService(ApplicationPluginRegistry applicationPluginRegistry,
                                    ApplicationRegistry applicationRegistry,
                                    LoginService loginService,
                                    LoginSessionStore loginSessionStore,
                                    SessionCookieManager sessionCookieManager) {
        this.applicationPluginRegistry = applicationPluginRegistry;
        this.applicationRegistry = applicationRegistry;
        this.loginService = loginService;
        this.loginSessionStore = loginSessionStore;
        this.sessionCookieManager = sessionCookieManager;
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
        // 1. 读取 query/form 参数，并剥离宿主私有确认标记。
        //    只认本入口自己发出的确认标记（值必须为 true），协议参数表不携带它进入插件，
        //    避免外部 RP 用同名参数伪造"已确认"绕过确认页。
        Map<String, String> parameters = requestParameters(request);
        boolean confirmed = "true".equals(parameters.remove(CONFIRM_MARKER));

        // 2. 按路径中的插件标识取插件，未注册直接拒绝，不回退到其他插件、不动当前会话。
        ApplicationPlugin plugin = applicationPluginRegistry.findByApplicationPluginId(applicationPluginId)
                .orElseThrow(() -> new BusinessException(ApplicationInstanceErrors.APPLICATION_PLUGIN_NOT_FOUND,
                        "Application plugin not found: " + applicationPluginId));

        // 3. 组装会话视图：当前登录人是插件判断归属的事实输入，只能由宿主从会话得出，
        //    插件不得也无从读取 Cookie 与会话存储。Cookie 在但会话已失效时按"无会话"交付，
        //    插件据此走幂等路径，而不是把失效会话当成当前用户。
        LogoutSessionView sessionView = sessionView(request, confirmed);

        // 4. 交插件校验并决策。插件不支持登出时抛契约异常，未覆盖方法统一拒绝且会话不动（见默认实现）。
        ParsedLogoutRequest parsed = plugin.parseLogoutRequest(applicationRegistry, parameters, sessionView);

        // 5. 需要确认且用户还没确认：只呈现确认页，先不终止。
        //    若用户已在确认页明确点过确认（confirmed=true），即使插件仍返回先确认也继续向下终止，
        //    否则确认往返会无限循环；归属与回跳合法性已由插件在本轮重新校验过。
        if (parsed.action() == LogoutAction.REQUIRE_CONFIRMATION && !confirmed) {
            writeConfirmationPage(response, request.getRequestURI(), parameters);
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

    /** 组装插件决策所需的会话事实视图。 */
    private LogoutSessionView sessionView(HttpServletRequest request, boolean confirmed) {
        // 1. 从 Cookie 读会话标识并查会话记录；任一步缺失都按无会话处理。
        Long currentUserId = null;
        String currentSessionId = null;
        String cookieSessionId = sessionCookieManager.readSessionId(request);
        if (cookieSessionId != null) {
            Optional<LoginSession> found = loginSessionStore.findById(cookieSessionId);
            if (found.isPresent()) {
                currentUserId = found.get().getUserId();
                currentSessionId = found.get().getSessionId();
            }
        }

        // 2. issuer 与 discovery 同源推导，保证插件校验的签发方与对外发布一致；
        //    请求方法原样交付（SAML 据此区分 Redirect/POST 绑定解码）。
        String issuer = ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();
        return new LogoutSessionView(currentUserId, currentSessionId, issuer,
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
     * 输出确认页：表单 POST 回同一统一入口，隐藏字段回传本单次请求参数并加确认标记。
     * 参数值全部做 HTML 转义；页面不回显任何参数明文文本节点，避免反射型内容注入。
     */
    private void writeConfirmationPage(HttpServletResponse response, String action,
                                       Map<String, String> parameters) throws IOException {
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
        html.append("<input type=\"hidden\" name=\"").append(CONFIRM_MARKER).append("\" value=\"true\">")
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
}
