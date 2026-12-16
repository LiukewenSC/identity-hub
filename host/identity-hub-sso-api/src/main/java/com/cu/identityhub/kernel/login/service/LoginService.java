package com.cu.identityhub.kernel.login.service;

import com.cu.identityhub.plugin.application.core.model.ParsedAuthorizationRequest;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.kernel.login.api.dto.FetchResultResp;
import com.cu.identityhub.kernel.login.service.FinishAuthResult;
import com.cu.identityhub.kernel.login.api.dto.LogoutResp;
import com.cu.identityhub.kernel.login.domain.LoginStateContext;
import com.cu.identityhub.kernel.login.domain.LoginSteps;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Optional;

/**
 * 登录流程服务：驱动登录态从创建、认证、会话建立到结果获取的完整流程。
 * 各方法对应 Open API 的登录端点，阶段推进交由 LoginFlowEngine。
 *
 * @author kewen
 * @since 2026-09-25
 */
public interface LoginService {

    /** 创建登录态；携带 sp_code 时解析目标应用与回跳载荷，命中已有会话时直接推进状态机。 */
    LoginInitResult initLoginState(String spCode, HttpServletRequest request, HttpServletResponse response);

    /** 由通用应用授权入口创建登录态：应用与授权参数已由应用插件解析完成。 */
    LoginInitResult initLoginState(ApplicationPluginInstanceView application,
                                   ParsedAuthorizationRequest authorizeRequest,
                                   HttpServletRequest request,
                                   HttpServletResponse response);

    /** 返回当前登录步骤快照（只读）。 */
    LoginSteps querySteps(LoginStateContext context);

    /** 回退第一步认证：仅 WAIT_STEP2_AUTHN 阶段可用，清空已认证的中间字段并回到第一步；请求供撤销审计补齐客户端上下文。 */
    LoginSteps undoStep1Authn(LoginStateContext context, HttpServletRequest request);

    /** 列出可用的第一步认证源：仅 WAIT_STEP1_AUTHN 阶段可用，同时写入本次登录的认证源白名单。 */
    ListAuthResult listFirstAuthns(LoginStateContext context);

    /** 发起第一步认证：仅 WAIT_STEP1_AUTHN 阶段可用；校验认证源后创建 PENDING 轨迹并返回入口 URL。 */
    BeginAuthResult beginFirstAuth(LoginStateContext context, String authenticationPluginInstanceId,
                                   String redirectUri);

    /** 完成第一步认证：仅 WAIT_STEP1_AUTHN 阶段可用；校验 trace、推进状态机并以登录态 CAS 提交。 */
    FinishAuthResult finishFirstAuth(LoginStateContext context, String traceId,
                                     HttpServletRequest request, HttpServletResponse response);

    /** 列出可用的第二步认证源：仅 WAIT_STEP2_AUTHN 阶段可用，排除第一步已用实例并写入第二步白名单。 */
    ListAuthResult listSecondAuthns(LoginStateContext context);

    /** 发起第二步认证：仅 WAIT_STEP2_AUTHN 阶段可用；创建携带预期身份的 PENDING 轨迹并返回入口 URL。 */
    BeginAuthResult beginSecondAuth(LoginStateContext context, String authenticationPluginInstanceId,
                                    String redirectUri);

    /** 完成第二步认证：仅 WAIT_STEP2_AUTHN 阶段可用；三方身份等式校验通过后推进状态机并以登录态 CAS 提交。 */
    FinishAuthResult finishSecondAuth(LoginStateContext context, String traceId,
                                      HttpServletRequest request, HttpServletResponse response);

    /** 获取登录结果：仅 LOGIN_COMPLETE 阶段可用；生成 CSRD 并把登录态 CAS 置为 FINISHED。 */
    FetchResultResp fetchResult(LoginStateContext context,
                                    HttpServletRequest request, HttpServletResponse response);

    /** 登出：删除绑定的登录会话并清理会话 cookie。 */
    LogoutResp logout(HttpServletRequest request, HttpServletResponse response);

    /**
     * 解析认证源有效图片（公开登录面取流）：实例自定义图优先，其次所属插件默认图。
     * 实例不存在、已禁用、插件未加载或两者皆无图片时返回空，不抛异常。
     */
    Optional<AuthenticationSourceIconResult> resolveAuthenticationSourceIcon(String authenticationPluginInstanceId);
}
