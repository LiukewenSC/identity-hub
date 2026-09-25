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

@RestController
@RequestMapping("/api/open/v2.0/public/login")
public class LoginStateController {

    private final LoginService loginService;

    public LoginStateController(LoginService loginService) {
        this.loginService = loginService;
    }

    @PostMapping("/init_login_state")
    public ApiResult<InitLoginStateResponse> initLoginState(
            @RequestBody(required = false) InitLoginStateRequest request,
            HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        String spCode = (request != null) ? request.getSpCode() : null;
        LoginInitResult result = loginService.initLoginState(spCode, httpRequest, httpResponse);
        return ApiResult.ok(new InitLoginStateResponse(result.getLoginStateId(), result.getCurrentSteps()));
    }

    @GetMapping("/query_steps")
    public ApiResult<QueryStepsResponse> querySteps(@LoginStateParam LoginState loginState) {
        return ApiResult.ok(new QueryStepsResponse(loginService.querySteps(loginState)));
    }

    @PostMapping("/undo_step1_authn")
    public ApiResult<QueryStepsResponse> undoStep1Authn(@LoginStateParam LoginState loginState) {
        LoginSteps steps = loginService.undoStep1Authn(loginState);
        return ApiResult.ok(new QueryStepsResponse(steps));
    }
}
