package com.cu.identityhub.admin.application;

import com.cu.identityhub.admin.application.dto.AddApplicationAccessGrantReq;
import com.cu.identityhub.admin.application.dto.ApplicationAccessGrantResp;
import com.cu.identityhub.core.web.ApiResult;
import com.cu.identityhub.host.audit.Audited;
import java.util.List;
import com.cu.identityhub.admin.security.AdminFunction;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 应用准入维护接口：准入行列表、新增与删除。
 *
 * <p>所有请求由管理登录会话保护；规则在应用域，本类只做 HTTP 映射。</p>
 *
 * @author kewen
 * @since 2026-12-11
 */
@RestController
@RequestMapping("/api/admin/v1/application-plugin-instances/{instanceId}/access-grants")
public class ApplicationAccessAdminController {

    /** 应用准入维护服务。 */
    private final ApplicationAccessAdminService adminService;

    public ApplicationAccessAdminController(ApplicationAccessAdminService adminService) {
        this.adminService = adminService;
    }

    /** 准入行列表：含展示名与主体类型。 */
    @GetMapping
    @AdminFunction(function = "application-access", operation = "read")
    public ApiResult<List<ApplicationAccessGrantResp>> list(@PathVariable String instanceId) {
        return ApiResult.ok(adminService.list(instanceId));
    }

    /** 新增准入行：结构化主键选择，表达式由服务端建构。 */
    @PostMapping
    @Audited(action = "admin.application_access.added", targetType = "APPLICATION_ACCESS",
            targetIdParam = "instanceId")
    @AdminFunction(function = "application-access", operation = "create")
    public ApiResult<ApplicationAccessGrantResp> add(@PathVariable String instanceId,
                                                     @RequestBody AddApplicationAccessGrantReq request) {
        return ApiResult.ok(adminService.add(instanceId, request));
    }

    /** 删除准入行：删除后立即影响后续判定。 */
    @DeleteMapping("/{grantId}")
    @Audited(action = "admin.application_access.deleted", targetType = "APPLICATION_ACCESS",
            targetIdParam = "grantId")
    @AdminFunction(function = "application-access", operation = "delete")
    public ApiResult<Void> delete(@PathVariable String instanceId,
                                  @PathVariable long grantId) {
        adminService.delete(instanceId, grantId);
        return ApiResult.ok();
    }
}
