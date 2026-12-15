package com.cu.identityhub.admin.userpolicy;

import com.cu.identityhub.admin.userpolicy.dto.UpdateUserPolicyReq;
import com.cu.identityhub.admin.userpolicy.dto.UserPolicyResp;
import com.cu.identityhub.core.web.ApiResult;
import com.cu.identityhub.host.audit.Audited;
import com.cu.identityhub.admin.security.AdminFunction;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户策略管理接口：读取与整组更新全局策略；会话段策略不在本变更范围。
 *
 * @author kewen
 * @since 2026-12-12
 */
@RestController
@RequestMapping("/api/admin/v1/user-policy")
public class UserPolicyAdminController {

    /** 用户策略管理面服务。 */
    private final UserPolicyAdminService adminService;

    public UserPolicyAdminController(UserPolicyAdminService adminService) {
        this.adminService = adminService;
    }

    /** 读取当前生效策略。 */
    @GetMapping
    @AdminFunction(function = "user-policy", operation = "read")
    public ApiResult<UserPolicyResp> getPolicy() {
        return ApiResult.ok(adminService.getPolicy());
    }

    /** 整组更新策略；非法表达式或越界数值由域服务整组拒绝。 */
    @PutMapping
    @Audited(action = "admin.user_policy.updated", targetType = "USER_POLICY")
    @AdminFunction(function = "user-policy", operation = "update")
    public ApiResult<UserPolicyResp> updatePolicy(@RequestBody UpdateUserPolicyReq request) {
        return ApiResult.ok(adminService.updatePolicy(request));
    }
}
