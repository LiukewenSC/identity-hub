package com.example.logindemo.filter;

import com.example.logindemo.application.ApplicationPlugin;
import com.example.logindemo.application.ApplicationPluginRegistry;
import com.example.logindemo.model.*;
import com.example.logindemo.repository.LoginStateRepository;
import com.example.logindemo.repository.OAuthApplicationRepository;
import com.example.logindemo.service.LoginInitResult;
import com.example.logindemo.service.LoginService;
import com.example.logindemo.service.impl.SpCodeCipher;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * OAuth2 SSO 入口过滤器：拦截 /oauth/authorize 的 GET 请求，校验参数与应用，
 * 构造并加密 sp_code 后创建登录态；已登录用户走 CSRD 快速回跳，
 * 否则跳转到登录页。过滤器顺序为 10，低于请求体缓存、高于 CSRF 校验。
 *
 * @author kewen
 * @since 2026-09-25
 */
@Component
@Order(10)
public class SecuritySSOFilter extends OncePerRequestFilter {

    /** 日志。 */
    private static final Logger log = LoggerFactory.getLogger(SecuritySSOFilter.class);

    /** OAuth2 应用仓储，按 client_id 定位应用。 */
    private final OAuthApplicationRepository oAuthApplicationRepository;

    /** 登录态仓储，SSO 快速回跳时加载登录态。 */
    private final LoginStateRepository loginStateRepository;

    /** 登录服务，负责创建登录态（含 SSO 复用）。 */
    private final LoginService loginService;

    /** 应用插件注册表，用于生成回跳指令。 */
    private final ApplicationPluginRegistry applicationPluginRegistry;

    /** sp_code 加密器。 */
    private final SpCodeCipher spCodeCipher;

    public SecuritySSOFilter(OAuthApplicationRepository oAuthApplicationRepository,
                             LoginStateRepository loginStateRepository,
                             LoginService loginService,
                             ApplicationPluginRegistry applicationPluginRegistry,
                             SpCodeCipher spCodeCipher) {
        this.oAuthApplicationRepository = oAuthApplicationRepository;
        this.loginStateRepository = loginStateRepository;
        this.loginService = loginService;
        this.applicationPluginRegistry = applicationPluginRegistry;
        this.spCodeCipher = spCodeCipher;
    }

    /** 仅处理 /oauth/authorize，其余路径直接放行。 */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"/oauth/authorize".equals(request.getRequestURI());
    }

    /**
     * 处理 SSO authorize：解析并校验 OAuth2 参数，构造 sp_code，创建登录态；
     * 命中已登录会话时直接生成 CSRD 并 302 回跳，否则 302 到登录页。
     */
    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (!"GET".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        // 1. 解析 OAuth2 authorize 参数；当前 Demo 只支持授权码流程。
        String clientId = request.getParameter("client_id");
        String redirectUri = request.getParameter("redirect_uri");
        String responseType = request.getParameter("response_type");
        String state = request.getParameter("state");
        String scope = request.getParameter("scope");

        // 2. 三个参数为 authorize 入口必需，response_type 只能是 code。
        if (clientId == null || redirectUri == null || !"code".equals(responseType)) {
            response.sendError(400, "Missing required OAuth2 parameters (client_id, redirect_uri, response_type=code)");
            return;
        }

        // 3. 当前只校验 client_id 是否存在，未将 redirect_uri 与应用登记值比对。
        OAuthApplication app = oAuthApplicationRepository.findByClientId(clientId).orElse(null);
        if (app == null) {
            response.sendError(400, "Unknown client_id: " + clientId);
            return;
        }

        // 4. 把 SP 的原始请求打包进载荷，登录完成后据此还原回跳地址与 state/scope。
        SpCodePayload payload = new SpCodePayload();
        payload.setSpRedirectUrl(redirectUri);
        payload.setApplicationId(app.getApplicationId());
        payload.setHttpMethod("GET");
        List<KeyValue> params = new ArrayList<>();
        if (state != null) {
            params.add(new KeyValue("state", state));
        }
        if (scope != null) {
            params.add(new KeyValue("scope", scope));
        }
        payload.setParameters(params);
        payload.setPostParameters(List.of());

        // 5. 加密后浏览器只能传递不透明的 spCode，登录态初始化时再解密还原。
        String spCode = spCodeCipher.encrypt(payload);

        // 6. 登录服务根据 cookie 判断能否直接复用已有会话。
        LoginInitResult result = loginService.initLoginState(spCode, request, response);

        // 7. 快速回跳只发生在已有会话直接推进到 LOGIN_COMPLETE 的情况。
        if (LoginStage.isComplete(result.getCurrentSteps().getStage())) {
            try {
                // 重新加载的是 init 方法已持久化的最终登录态，而不是仅含步骤的结果对象。
                LoginState loginState = loginStateRepository.findById(result.getLoginStateId()).orElse(null);
                if (loginState != null) {
                    ApplicationPlugin plugin = applicationPluginRegistry.getDefaultPlugin();
                    CrossSiteRedirectDirective csrd = plugin.generateCsrd(
                            loginState, loginState.getUdAccountUuid(), redirectUri, state);

                    // 与 fetch_result 一致，签发结果后结束本次登录态，防止重复消费。
                    loginState.setStage(LoginStage.FINISHED);
                    loginStateRepository.update(loginState);

                    // 快速路径不经过前端 CSRD 执行器，因此在过滤器内直接拼 URL 并 302。
                    StringBuilder url = new StringBuilder(csrd.getAction());
                    if (csrd.getParameters() != null && !csrd.getParameters().isEmpty()) {
                        url.append("?");
                        for (int i = 0; i < csrd.getParameters().size(); i++) {
                            if (i > 0) {
                                url.append("&");
                            }
                            url.append(URLEncoder.encode(csrd.getParameters().get(i).getKey(), StandardCharsets.UTF_8));
                            url.append("=");
                            url.append(URLEncoder.encode(csrd.getParameters().get(i).getValue(), StandardCharsets.UTF_8));
                        }
                    }
                    response.sendRedirect(url.toString());
                    return;
                }
            } catch (Exception e) {
                // 快速路径失败不阻断 SSO，退回登录页让用户按普通流程重新完成认证。
                log.warn("SSO fast path failed, falling back to login page", e);
            }
        }

        // 8. 常规路径：把登录态 ID 交给登录页，后续所有接口都围绕该 ID 推进。
        String loginUrl = "/frontend/login/#/login?loginStateId=" + result.getLoginStateId();
        response.sendRedirect(loginUrl);
    }
}
