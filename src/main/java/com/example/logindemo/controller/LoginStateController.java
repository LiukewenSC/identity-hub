package com.example.logindemo.controller;

import com.example.logindemo.controller.dto.InitLoginStateRequest;
import com.example.logindemo.controller.dto.InitLoginStateResponse;
import com.example.logindemo.controller.dto.QueryStepsResponse;
import com.example.logindemo.model.ApiResult;
import com.example.logindemo.model.LoginState;
import com.example.logindemo.model.LoginSteps;
import com.example.logindemo.resolver.LoginStateParam;
import com.example.logindemo.service.LoginInitResult;
import com.example.logindemo.service.LoginService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.*;

/**
 * 登录态端点：初始化登录态、查询步骤与撤销第一步认证，
 * 路径前缀 /api/open/v2.0/public/login。
 *
 * @author kewen
 * @since 2026-09-25
 */
@RestController
@RequestMapping("/api/open/v2.0/public/login")
public class LoginStateController {

    /** 登录流程服务。 */
    private final LoginService loginService;

    public LoginStateController(LoginService loginService) {
        this.loginService = loginService;
    }

    /** 初始化登录态：可选 spCode；命中已有会话时返回已推进的步骤。 */
    @PostMapping("/init_login_state")
    public ApiResult<InitLoginStateResponse> initLoginState(
            @RequestBody(required = false) InitLoginStateRequest request,
            HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        // 请求体允许为空，空请求按普通登录处理；spCode 决定目标应用与 SP 回跳信息。
        String spCode = (request != null) ? request.getSpCode() : null;
        // SSO 复用会话时服务层会通过 response 重新写入会话 cookie。
        LoginInitResult result = loginService.initLoginState(spCode, httpRequest, httpResponse);
        return ApiResult.ok(new InitLoginStateResponse(result.getLoginStateId(), result.getCurrentSteps()));
    }

    /** 查询当前登录步骤快照。 */
    @GetMapping("/query_steps")
    public ApiResult<QueryStepsResponse> querySteps(@LoginStateParam LoginState loginState) {
        return ApiResult.ok(new QueryStepsResponse(loginService.querySteps(loginState)));
    }

    /** 撤销第一步认证：仅 WAIT_STEP2_AUTHN 阶段可用。 */
    @PostMapping("/undo_step1_authn")
    public ApiResult<QueryStepsResponse> undoStep1Authn(@LoginStateParam LoginState loginState) {
        LoginSteps steps = loginService.undoStep1Authn(loginState);
        return ApiResult.ok(new QueryStepsResponse(steps));
    }
}
