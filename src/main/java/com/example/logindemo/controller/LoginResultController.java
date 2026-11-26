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

@RestController
@RequestMapping("/api/open/v2.0/public/login")
public class LoginResultController {

    private final LoginService loginService;

    public LoginResultController(LoginService loginService) {
        this.loginService = loginService;
    }

    @PostMapping("/fetch_result")
    public ApiResult<FetchResultResponse> fetchResult(
            @LoginStateParam LoginState loginState,
            HttpServletRequest request, HttpServletResponse response) {
        if (loginState.getStage() != LoginStage.LOGIN_COMPLETE) {
            throw new BusinessException(ErrorCode.STAGE_NOT_ALLOWED, "fetch_result requires LOGIN_COMPLETE");
        }
        return ApiResult.ok(loginService.fetchResult(loginState, request, response));
    }
}
