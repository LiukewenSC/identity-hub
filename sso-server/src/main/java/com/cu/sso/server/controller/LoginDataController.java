package com.cu.sso.server.controller;

import com.cu.sso.application.core.host.ApplicationRegistry;
import com.cu.sso.application.core.model.ApplicationInstanceView;
import com.cu.sso.server.controller.dto.LoginDataResponse;
import com.cu.sso.server.model.ApiResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 前端登录数据端点：返回登录页初始化所需的客户端信息。
 *
 * @author kewen
 * @since 2026-12-07
 */
@RestController
@RequestMapping("/api/public/bff/v1.2/frontend")
public class LoginDataController {

    /** 通用应用注册表。 */
    private final ApplicationRegistry applicationRegistry;

    public LoginDataController(ApplicationRegistry applicationRegistry) {
        this.applicationRegistry = applicationRegistry;
    }

    /** 返回默认应用的应用键；默认应用缺失时返回 null。 */
    @GetMapping("/login_data")
    public ApiResult<LoginDataResponse> loginData() {
        ApplicationInstanceView defaultApplication = applicationRegistry.findDefault().orElse(null);
        String applicationKey = defaultApplication == null ? null : defaultApplication.getApplicationKey();
        return ApiResult.ok(new LoginDataResponse(applicationKey));
    }
}
