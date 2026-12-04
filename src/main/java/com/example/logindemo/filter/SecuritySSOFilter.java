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

        // 1. Parse OAuth2 authorize params
        String clientId = request.getParameter("client_id");
        String redirectUri = request.getParameter("redirect_uri");
        String responseType = request.getParameter("response_type");
        String state = request.getParameter("state");
        String scope = request.getParameter("scope");

        // 2. Validate
        if (clientId == null || redirectUri == null || !"code".equals(responseType)) {
            response.sendError(400, "Missing required OAuth2 parameters (client_id, redirect_uri, response_type=code)");
            return;
        }

        // 3. Look up application
        OAuthApplication app = oAuthApplicationRepository.findByClientId(clientId).orElse(null);
        if (app == null) {
            response.sendError(400, "Unknown client_id: " + clientId);
            return;
        }

        // 4. Build SpCodePayload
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

        // 5. Encrypt to spCode
        String spCode = spCodeCipher.encrypt(payload);

        // 6. Init login state (handles SSO reuse internally)
        LoginInitResult result = loginService.initLoginState(spCode, request, response);

        // 7. Check if already LOGIN_COMPLETE (SSO reuse) — generate CSRD via application plugin
        if (LoginStage.isComplete(result.getCurrentSteps().getStage())) {
            try {
                LoginState loginState = loginStateRepository.findById(result.getLoginStateId()).orElse(null);
                if (loginState != null) {
                    ApplicationPlugin plugin = applicationPluginRegistry.getDefaultPlugin();
                    CrossSiteRedirectDirective csrd = plugin.generateCsrd(
                            loginState, loginState.getUdAccountUuid(), redirectUri, state);

                    // Mark login state as finished
                    loginState.setStage(LoginStage.FINISHED);
                    loginStateRepository.update(loginState);

                    // Build redirect URL from CSRD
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
                log.warn("SSO fast path failed, falling back to login page", e);
            }
        }

        // 8. Normal path: redirect to login page
        String loginUrl = "/frontend/login/#/login?loginStateId=" + result.getLoginStateId();
        response.sendRedirect(loginUrl);
    }
}
