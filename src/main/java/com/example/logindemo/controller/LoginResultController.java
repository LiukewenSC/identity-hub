package com.example.logindemo.controller;

import com.example.logindemo.controller.dto.FetchResultResponse;
import com.example.logindemo.exception.BusinessException;
import com.example.logindemo.exception.ErrorCode;
import com.example.logindemo.model.ApiResult;
import com.example.logindemo.model.LoginStage;
import com.example.logindemo.model.LoginState;
import com.example.logindemo.resolver.LoginStateParam;
import com.example.logindemo.service.LoginService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 登录结果端点：登录完成后取出跨站跳转指令（CSRD）。
 *
 * @author kewen
 * @since 2026-09-25
 */
@RestController
@RequestMapping("/api/open/v2.0/public/login")
public class LoginResultController {

    /** 登录流程服务。 */
    private final LoginService loginService;

    public LoginResultController(LoginService loginService) {
        this.loginService = loginService;
    }

    /** 获取登录结果：仅 LOGIN_COMPLETE 阶段可用；返回 CSRD 并把登录态置为 FINISHED。 */
    @PostMapping("/fetch_result")
    public ApiResult<FetchResultResponse> fetchResult(
            @LoginStateParam LoginState loginState,
            HttpServletRequest request, HttpServletResponse response) {
        // 控制器先做阶段防御，服务层仍会重复校验，保证其他调用入口也不能提前消费结果。
        if (loginState.getStage() != LoginStage.LOGIN_COMPLETE) {
            throw new BusinessException(ErrorCode.STAGE_NOT_ALLOWED, "fetch_result requires LOGIN_COMPLETE");
        }
        // 生成 CSRD 会写入一次性授权码，服务内部会将登录态标记为 FINISHED。
        return ApiResult.ok(loginService.fetchResult(loginState, request, response));
    }
}
