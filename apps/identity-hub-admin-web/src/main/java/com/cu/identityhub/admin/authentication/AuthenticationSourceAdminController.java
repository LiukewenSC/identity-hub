package com.cu.identityhub.admin.authentication;

import com.cu.identityhub.admin.authentication.dto.AuthenticationSourceDetailResp;
import com.cu.identityhub.admin.authentication.dto.AuthenticationSourceSummaryResp;
import com.cu.identityhub.admin.authentication.dto.CreateAuthenticationSourceReq;
import com.cu.identityhub.admin.authentication.dto.EnableAuthenticationSourceReq;
import com.cu.identityhub.admin.authentication.dto.PluginCatalogItemResp;
import com.cu.identityhub.admin.authentication.dto.UpdateAuthenticationSourceReq;
import com.cu.identityhub.core.web.ApiResult;
import com.cu.identityhub.host.audit.Audited;
import com.cu.identityhub.admin.security.AdminFunction;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 认证源管理接口：插件目录、列表、创建、详情、修改、启用/禁用和删除。
 * 所有请求由 AdminSessionFilter 保护，响应不返回原始 attributes 或密钥值。
 *
 * @author kewen
 * @since 2026-12-07
 */
@RestController
@RequestMapping("/api/admin/v1")
public class AuthenticationSourceAdminController {

    private final AuthenticationSourceAdminService adminService;

    public AuthenticationSourceAdminController(AuthenticationSourceAdminService adminService) {
        this.adminService = adminService;
    }

    /** 插件目录：返回已加载插件及其 schema 状态。 */
    @GetMapping("/authentication-plugins")
    @AdminFunction(function = "authentication-source", operation = "read")
    public ApiResult<List<PluginCatalogItemResp>> listPlugins() {
        return ApiResult.ok(adminService.listPlugins());
    }

    /** 管理列表：包含禁用实例，不返回配置值。 */
    @GetMapping("/authentication-sources")
    @AdminFunction(function = "authentication-source", operation = "read")
    public ApiResult<List<AuthenticationSourceSummaryResp>> listSources() {
        return ApiResult.ok(adminService.listSources());
    }

    /** 创建认证源：宿主字段 + schema 驱动的 configValues。 */
    @PostMapping("/authentication-sources")
    @Audited(action = "admin.auth_source.created", targetType = "AUTH_SOURCE")
    @AdminFunction(function = "authentication-source", operation = "create")
    public ApiResult<AuthenticationSourceDetailResp> create(@RequestBody CreateAuthenticationSourceReq request) {
        return ApiResult.ok(adminService.create(request));
    }

    /** 详情：只返回 schema 声明的非密钥字段值和密钥 configured 状态。 */
    @GetMapping("/authentication-sources/{instanceId}")
    @AdminFunction(function = "authentication-source", operation = "read")
    public ApiResult<AuthenticationSourceDetailResp> get(@PathVariable String instanceId) {
        return ApiResult.ok(adminService.getSource(instanceId));
    }

    /** 修改认证源：实例 ID/插件 ID 不可变，启用状态走独立端点。 */
    @PutMapping("/authentication-sources/{instanceId}")
    @Audited(action = "admin.auth_source.updated", targetType = "AUTH_SOURCE",
            targetIdParam = "instanceId")
    @AdminFunction(function = "authentication-source", operation = "update")
    public ApiResult<AuthenticationSourceDetailResp> update(@PathVariable String instanceId,
                                                        @RequestBody UpdateAuthenticationSourceReq request) {
        return ApiResult.ok(adminService.update(instanceId, request));
    }

    /** 启用/禁用：只切换 enabled，不触碰插件配置。 */
    @PatchMapping("/authentication-sources/{instanceId}/enabled")
    @Audited(action = "admin.auth_source.enabled", targetType = "AUTH_SOURCE",
            targetIdParam = "instanceId")
    @AdminFunction(function = "authentication-source", operation = "enable")
    public ApiResult<AuthenticationSourceSummaryResp> setEnabled(@PathVariable String instanceId,
                                                             @RequestBody EnableAuthenticationSourceReq request) {
        return ApiResult.ok(adminService.setEnabled(instanceId, request.enabled()));
    }

    /** 永久删除认证源。 */
    @DeleteMapping("/authentication-sources/{instanceId}")
    @Audited(action = "admin.auth_source.deleted", targetType = "AUTH_SOURCE",
            targetIdParam = "instanceId")
    @AdminFunction(function = "authentication-source", operation = "delete")
    public ApiResult<Void> delete(@PathVariable String instanceId) {
        adminService.delete(instanceId);
        return ApiResult.ok();
    }
}
