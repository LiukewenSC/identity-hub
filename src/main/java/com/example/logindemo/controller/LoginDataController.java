package com.example.logindemo.controller;

import com.example.logindemo.controller.dto.LoginDataResponse;
import com.example.logindemo.model.ApiResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/public/bff/v1.2/frontend")
public class LoginDataController {

    @GetMapping("/login_data")
    public ApiResult<LoginDataResponse> loginData() {
        return ApiResult.ok(new LoginDataResponse("demo_app"));
    }
}
