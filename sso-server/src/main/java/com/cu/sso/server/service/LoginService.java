package com.cu.sso.server.service;

import com.cu.sso.application.core.model.ApplicationAuthorizeRequest;
import com.cu.sso.application.core.model.ApplicationPluginInstanceView;
import com.cu.sso.server.controller.dto.FetchResultResponse;
import com.cu.sso.server.controller.dto.FinishAuthResult;
import com.cu.sso.server.controller.dto.LogoutResponse;
import com.cu.sso.server.model.LoginState;
import com.cu.sso.server.model.LoginSteps;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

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
                                   ApplicationAuthorizeRequest authorizeRequest,
                                   HttpServletRequest request,
                                   HttpServletResponse response);

    /** 返回当前登录步骤快照（只读）。 */
    LoginSteps querySteps(LoginState loginState);

    /** 回退第一步认证：仅 WAIT_STEP2_AUTHN 阶段可用，清空已认证的中间字段并回到第一步。 */
    LoginSteps undoStep1Authn(LoginState loginState);

    /** 列出可用的第一步认证源：仅 WAIT_STEP1_AUTHN 阶段可用，同时写入本次登录的认证源白名单。 */
    ListAuthResult listFirstAuthns(LoginState loginState);

    /** 发起第一步认证：仅 WAIT_STEP1_AUTHN 阶段可用；校验认证源后创建 PENDING 轨迹并返回入口 URL。 */
    BeginAuthResult beginFirstAuth(LoginState loginState, String authenticationPluginInstanceId, String redirectUri);

    /** 完成第一步认证：仅 WAIT_STEP1_AUTHN 阶段可用；原子消费 trace、校验用户状态并推进状态机。 */
    FinishAuthResult finishFirstAuth(LoginState loginState, String traceId,
                                     HttpServletRequest request, HttpServletResponse response);

    /** 获取登录结果：仅 LOGIN_COMPLETE 阶段可用；生成 CSRD 并把登录态置为 FINISHED（一次性消费）。 */
    FetchResultResponse fetchResult(LoginState loginState,
                                    HttpServletRequest request, HttpServletResponse response);

    /** 登出：删除绑定的登录会话并清理会话 cookie。 */
    LogoutResponse logout(HttpServletRequest request, HttpServletResponse response);
}
