package com.cu.identityhub.portal.security;

import com.cu.identityhub.kernel.internalclient.ExchangeResult;
import com.cu.identityhub.kernel.internalclient.InternalAppEnd;
import com.cu.identityhub.kernel.internalclient.InternalAppLoginClient;
import com.cu.identityhub.kernel.internalclient.InternalAppSession;
import com.cu.identityhub.kernel.internalclient.InternalAppSessionCookies;
import com.cu.identityhub.kernel.web.security.SessionCookieSettings;
import com.cu.identityhub.portal.security.dto.PortalExchangeReq;
import com.cu.identityhub.portal.security.dto.PortalLogoutResp;
import com.cu.identityhub.portal.security.dto.PortalMeResp;
import com.cu.identityhub.portal.user.PortalAvatarService;
import com.cu.identityhub.core.web.ApiResult;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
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

    /** 门户头像服务（仅供 /me 与换码响应携带头像引用）。 */
    private final PortalAvatarService avatarService;

    /** 会话 Cookie 安全属性（与 SSO 会话共用同一配置出口，清理路径同样适用）。 */
    private final SessionCookieSettings cookieSettings;

    /**
     * 构造鉴权控制器（本地默认 Cookie 设置，供独立单元测试装配）。
     *
     * @param loginClient   内部应用登录客户端
     * @param avatarService 门户头像服务
     */
    public PortalAuthController(InternalAppLoginClient loginClient, PortalAvatarService avatarService) {
        this(loginClient, avatarService, SessionCookieSettings.defaults());
    }

    /**
     * 构造鉴权控制器。
     *
     * @param loginClient    内部应用登录客户端
     * @param avatarService  门户头像服务
     * @param cookieSettings 会话 Cookie 安全属性
     */
    @Autowired
    public PortalAuthController(InternalAppLoginClient loginClient, PortalAvatarService avatarService,
                                SessionCookieSettings cookieSettings) {
        this.loginClient = loginClient;
        this.avatarService = avatarService;
        this.cookieSettings = cookieSettings == null
                ? SessionCookieSettings.defaults() : cookieSettings;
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
        InternalAppSessionCookies.write(response, InternalAppEnd.PORTAL, result.sessionId(), cookieSettings);
        return ApiResult.ok(new PortalMeResp(result.sub(), result.name(),
                avatarService.avatarFileIdByEmployeeNo(result.sub())));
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
        return ApiResult.ok(new PortalMeResp(session.getSub(), session.getName(),
                avatarService.currentAvatarFileId(session)));
    }

    /**
     * 登出：先生成标准 RP 登出地址，再撤销门户会话并清除其 Cookie。
     * 若只清门户会话，前端再次进入门户会被仍有效的 IdP 会话静默重新登录，退出看起来无效；
     * 因此浏览器随后整页跳 OP 登出端点终止 IdP 会话（见登录客户端的地址构造）。
     *
     * @param request HTTP 请求
     * @param response HTTP 响应（清除会话 Cookie）
     * @return 含 OP 登出地址的响应体（无可用地址时 redirectUri 为空，前端回退本地跳转）
     */
    @PostMapping("/logout")
    public ApiResult<PortalLogoutResp> logout(HttpServletRequest request, HttpServletResponse response) {
        // 1. 先取 OP 登出地址：它依赖端内会话里暂存的 hint，会话一旦撤销就取不到了，顺序不能反。
        String sessionId = InternalAppSessionCookies.read(request, InternalAppEnd.PORTAL);
        String redirectUri = loginClient.logoutRedirectUrl(InternalAppEnd.PORTAL, sessionId)
                .orElse(null);

        // 2. 再撤销本端会话并清 Cookie；另一端会话不受影响。
        loginClient.revoke(InternalAppEnd.PORTAL, sessionId);
        InternalAppSessionCookies.clear(response, InternalAppEnd.PORTAL, cookieSettings);
        return ApiResult.ok(new PortalLogoutResp(redirectUri));
    }
}
