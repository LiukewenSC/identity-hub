package com.cu.identityhub.portal.security;

import com.cu.identityhub.kernel.internalclient.ExchangeResult;
import com.cu.identityhub.kernel.internalclient.InternalAppEnd;
import com.cu.identityhub.kernel.internalclient.InternalAppLoginClient;
import com.cu.identityhub.kernel.internalclient.InternalAppSession;
import com.cu.identityhub.kernel.internalclient.InternalAppSessionCookies;
import com.cu.identityhub.portal.security.dto.PortalExchangeReq;
import com.cu.identityhub.kernel.login.service.LoginService;
import com.cu.identityhub.portal.security.dto.PortalMeResp;
import com.cu.identityhub.core.web.ApiResult;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 门户登录端点：授权码换码建会话、当前登录人查询与登出。换码经内部应用登录客户端走标准校验，
 * 成功后下发门户会话 Cookie；`/me` 与登出由会话过滤器保证已登录。
 *
 * @author kewen
 * @since 2026-12-11
 */
@RestController
@RequestMapping("/api/portal/v1/auth")
public class PortalAuthController {

    /** 内部应用登录客户端。 */
    private final InternalAppLoginClient loginClient;

    /** 宿主登录服务（复用其 IdP 会话登出：删除登录会话并清除 IdP Cookie）。 */
    private final LoginService loginService;

    /**
     * 构造鉴权控制器。
     *
     * @param loginClient 内部应用登录客户端
     * @param loginService 宿主登录服务
     */
    public PortalAuthController(InternalAppLoginClient loginClient, LoginService loginService) {
        this.loginClient = loginClient;
        this.loginService = loginService;
    }

    /**
     * 授权码换码并建立门户会话。
     *
     * @param request 换码请求
     * @param response HTTP 响应（写会话 Cookie）
     * @return 当前登录人
     */
    @PostMapping("/exchange")
    public ApiResult<PortalMeResp> exchange(@RequestBody PortalExchangeReq request,
                                            HttpServletResponse response) {
        ExchangeResult result = loginClient.exchange(InternalAppEnd.PORTAL,
                request.code(), request.redirectUri(), request.nonce(),
                request.state(), request.expectedState());
        InternalAppSessionCookies.write(response, InternalAppEnd.PORTAL, result.sessionId());
        return ApiResult.ok(new PortalMeResp(result.sub(), result.name()));
    }

    /**
     * 查询当前登录人（会话由过滤器校验并写入请求属性）。
     *
     * @param request HTTP 请求
     * @return 当前登录人
     */
    @GetMapping("/me")
    public ApiResult<PortalMeResp> me(HttpServletRequest request) {
        InternalAppSession session = (InternalAppSession) request.getAttribute(
                PortalSessionFilter.SESSION_ATTRIBUTE);
        return ApiResult.ok(new PortalMeResp(session.getSub(), session.getName()));
    }

    /**
     * 登出：撤销门户会话并清除其 Cookie，同时终止 IdP 登录会话。
     * 若只清门户会话，前端再次进入门户会被仍有效的 IdP 会话静默重新登录，退出看起来无效。
     *
     * @param request HTTP 请求
     * @param response HTTP 响应（清除会话 Cookie）
     * @return 空响应体
     */
    @PostMapping("/logout")
    public ApiResult<Void> logout(HttpServletRequest request, HttpServletResponse response) {
        loginClient.revoke(InternalAppEnd.PORTAL,
                InternalAppSessionCookies.read(request, InternalAppEnd.PORTAL));
        InternalAppSessionCookies.clear(response, InternalAppEnd.PORTAL);
        loginService.logout(request, response);
        return ApiResult.ok();
    }
}
