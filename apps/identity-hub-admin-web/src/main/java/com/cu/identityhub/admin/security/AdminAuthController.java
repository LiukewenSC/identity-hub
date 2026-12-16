package com.cu.identityhub.admin.security;

import com.cu.identityhub.admin.permission.dto.AllowedOperationResp;
import com.cu.identityhub.admin.permission.dto.MenuTreeResp;
import com.cu.identityhub.admin.security.dto.AdminExchangeReq;
import com.cu.identityhub.admin.security.dto.AdminLogoutResp;
import com.cu.identityhub.admin.security.dto.AdminMeResp;
import com.cu.identityhub.admin.security.dto.AdminMyPermissionsResp;
import com.cu.identityhub.host.permission.PermissionEvaluationService;
import com.cu.identityhub.host.permission.PermissionPreview;
import com.cu.identityhub.host.permission.PermissionSystemService;
import com.cu.identityhub.host.permission.PermissionSystemView;
import com.cu.identityhub.kernel.internalclient.ExchangeResult;
import com.cu.identityhub.kernel.internalclient.InternalAppEnd;
import com.cu.identityhub.kernel.internalclient.InternalAppLoginClient;
import com.cu.identityhub.kernel.internalclient.InternalAppSession;
import com.cu.identityhub.kernel.internalclient.InternalAppSessionCookies;
import com.cu.identityhub.kernel.web.security.SessionCookieSettings;
import com.cu.identityhub.core.web.ApiResult;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端登录端点：授权码换码建会话、当前登录人查询与登出。换码经内部应用登录客户端走标准校验，
 * 成功后下发管理端会话 Cookie；`/me` 与登出由会话过滤器保证已登录。
 *
 * @author kewen
 * @since 2026-12-11
 */
@RestController
@RequestMapping("/api/admin/v1/auth")
public class AdminAuthController {

    /** 内部应用登录客户端。 */
    private final InternalAppLoginClient loginClient;

    /** 权限系统服务（内置系统解析）。 */
    private final PermissionSystemService systemService;

    /** 权限判定服务（当前用户操作集与菜单树）。 */
    private final PermissionEvaluationService evaluation;

    /** 会话 Cookie 安全属性（与 SSO 会话共用同一配置出口，清理路径同样适用）。 */
    private final SessionCookieSettings cookieSettings;

    /**
     * 构造鉴权控制器（本地默认 Cookie 设置，供独立单元测试装配）。
     *
     * @param loginClient   内部应用登录客户端
     * @param systemService 权限系统服务
     * @param evaluation    权限判定服务
     */
    public AdminAuthController(InternalAppLoginClient loginClient,
                               PermissionSystemService systemService,
                               PermissionEvaluationService evaluation) {
        this(loginClient, systemService, evaluation, SessionCookieSettings.defaults());
    }

    /**
     * 构造鉴权控制器。
     *
     * @param loginClient    内部应用登录客户端
     * @param systemService  权限系统服务
     * @param evaluation     权限判定服务
     * @param cookieSettings 会话 Cookie 安全属性
     */
    @Autowired
    public AdminAuthController(InternalAppLoginClient loginClient,
                               PermissionSystemService systemService,
                               PermissionEvaluationService evaluation,
                               SessionCookieSettings cookieSettings) {
        this.loginClient = loginClient;
        this.systemService = systemService;
        this.evaluation = evaluation;
        this.cookieSettings = cookieSettings == null
                ? SessionCookieSettings.defaults() : cookieSettings;
    }

    /**
     * 授权码换码并建立管理端会话。
     *
     * @param request 换码请求
     * @param response HTTP 响应（写会话 Cookie）
     * @return 当前登录人
     */
    @PostMapping("/exchange")
    public ApiResult<AdminMeResp> exchange(@RequestBody AdminExchangeReq request,
                                           HttpServletResponse response) {
        ExchangeResult result = loginClient.exchange(InternalAppEnd.ADMIN,
                request.code(), request.redirectUri(), request.nonce(),
                request.state(), request.expectedState());
        InternalAppSessionCookies.write(response, InternalAppEnd.ADMIN, result.sessionId(), cookieSettings);
        return ApiResult.ok(new AdminMeResp(result.sub(), result.name()));
    }

    /**
     * 查询当前登录人（会话由过滤器校验并写入请求属性）。
     *
     * @param request HTTP 请求
     * @return 当前登录人
     */
    @GetMapping("/me")
    public ApiResult<AdminMeResp> me(HttpServletRequest request) {
        InternalAppSession session = (InternalAppSession) request.getAttribute(
                AdminSessionFilter.SESSION_ATTRIBUTE);
        return ApiResult.ok(new AdminMeResp(session.getSub(), session.getName()));
    }

    /**
     * 查询当前登录人在内置权限系统下的允许操作与可见菜单树（无任何授权时返回空集，不拒绝）。
     *
     * @param request HTTP 请求（会话由过滤器校验并写入请求属性）
     * @return 当前用户权限视图
     */
    @GetMapping("/my-permissions")
    public ApiResult<AdminMyPermissionsResp> myPermissions(HttpServletRequest request) {
        InternalAppSession session = (InternalAppSession) request.getAttribute(
                AdminSessionFilter.SESSION_ATTRIBUTE);
        PermissionSystemView builtin = systemService.findBuiltin();
        PermissionPreview preview = session.getUserId() != null
                ? evaluation.previewByUserId(builtin.id(), session.getUserId())
                : evaluation.preview(builtin.id(), session.getSub());
        return ApiResult.ok(toMyPermissionsResp(preview));
    }

    /**
     * 登出：先生成标准 RP 登出地址，再撤销管理端会话并清除其 Cookie。
     * 若只清管理端会话，前端再次进入管理端会被仍有效的 IdP 会话静默重新登录，退出看起来无效；
     * 因此浏览器随后整页跳 OP 登出端点终止 IdP 会话（见登录客户端的地址构造）。
     *
     * @param request HTTP 请求
     * @param response HTTP 响应（清除会话 Cookie）
     * @return 含 OP 登出地址的响应体（无可用地址时 redirectUri 为空，前端回退本地跳转）
     */
    @PostMapping("/logout")
    public ApiResult<AdminLogoutResp> logout(HttpServletRequest request, HttpServletResponse response) {
        // 1. 先取 OP 登出地址：它依赖端内会话里暂存的 hint，会话一旦撤销就取不到了，顺序不能反。
        String sessionId = InternalAppSessionCookies.read(request, InternalAppEnd.ADMIN);
        String redirectUri = loginClient.logoutRedirectUrl(InternalAppEnd.ADMIN, sessionId)
                .orElse(null);

        // 2. 再撤销本端会话并清 Cookie；另一端会话不受影响。
        loginClient.revoke(InternalAppEnd.ADMIN, sessionId);
        InternalAppSessionCookies.clear(response, InternalAppEnd.ADMIN, cookieSettings);
        return ApiResult.ok(new AdminLogoutResp(redirectUri));
    }

    // 库读模型在此映射为宿主 Resp，与权限预览的线格式保持一致（菜单树同形）。
    private static AdminMyPermissionsResp toMyPermissionsResp(PermissionPreview preview) {
        List<AllowedOperationResp> operations = preview.operations() == null ? List.of()
                : preview.operations().stream()
                        .map(op -> new AllowedOperationResp(op.functionCode(), op.operationCode())).toList();
        List<MenuTreeResp> menus = preview.menus() == null ? List.of()
                : preview.menus().stream().map(MenuTreeResp::from).toList();
        return new AdminMyPermissionsResp(operations, menus);
    }

}
