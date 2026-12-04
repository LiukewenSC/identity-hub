package com.example.logindemo.controller;

import com.example.logindemo.controller.dto.LoginDataResponse;
import com.example.logindemo.model.ApiResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 前端登录数据端点：返回登录页初始化所需的客户端信息。
 *
 * @author kewen
 * @since 2026-09-25
 */
@RestController
@RequestMapping("/api/public/bff/v1.2/frontend")
public class LoginDataController {

    /** 返回固定客户端 ID demo_app */
    @GetMapping("/login_data")
    public ApiResult<LoginDataResponse> loginData() {
        return ApiResult.ok(new LoginDataResponse("demo_app"));
    }
}
