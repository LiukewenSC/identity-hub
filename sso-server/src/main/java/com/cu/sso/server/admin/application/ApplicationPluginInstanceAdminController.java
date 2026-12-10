package com.cu.sso.server.admin.application;

import com.cu.sso.server.admin.application.dto.ApplicationPluginCatalogItemResp;
import com.cu.sso.server.admin.application.dto.ApplicationPluginInstanceDetailResp;
import com.cu.sso.server.admin.application.dto.ApplicationPluginInstanceSummaryResp;
import com.cu.sso.server.admin.application.dto.CreateApplicationPluginInstanceReq;
import com.cu.sso.server.admin.application.dto.EnableApplicationPluginInstanceReq;
import com.cu.sso.server.admin.application.dto.SetApplicationPermissionSystemReq;
import com.cu.sso.server.admin.application.dto.SetDefaultApplicationPluginInstanceReq;
import com.cu.sso.server.admin.application.dto.UpdateApplicationPluginInstanceReq;
import com.cu.sso.server.web.api.ApiResult;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 应用实例管理接口：应用插件目录、列表、创建、详情、修改、启用/禁用、默认应用和删除。
 * 所有请求由 AdminTokenFilter 保护，响应不返回原始 attributes 或密钥值。
 * @author kewen
 * @since 2026-12-07
 */
@RestController
@RequestMapping("/api/admin/v1")
public class ApplicationPluginInstanceAdminController {

    private final ApplicationPluginInstanceAdminService adminService;

    public ApplicationPluginInstanceAdminController(ApplicationPluginInstanceAdminService adminService) {
        this.adminService = adminService;
    }

    /** 应用插件目录：返回已加载插件及其 schema 状态。 */
    @GetMapping("/application-plugins")
    public ApiResult<List<ApplicationPluginCatalogItemResp>> listPlugins() {
        return ApiResult.ok(adminService.listPlugins());
    }

    /** 管理列表：包含禁用实例，不返回配置值。 */
    @GetMapping("/application-plugin-instances")
    public ApiResult<List<ApplicationPluginInstanceSummaryResp>> listInstances() {
        return ApiResult.ok(adminService.listInstances());
    }

    /** 创建应用实例：宿主字段 + schema 驱动的 configValues。 */
    @PostMapping("/application-plugin-instances")
    public ApiResult<ApplicationPluginInstanceDetailResp> create(
            @RequestBody CreateApplicationPluginInstanceReq request) {
        return ApiResult.ok(adminService.create(request));
    }

    /** 详情：只返回 schema 声明的非密钥字段值和密钥 configured 状态。 */
    @GetMapping("/application-plugin-instances/{instanceId}")
    public ApiResult<ApplicationPluginInstanceDetailResp> get(@PathVariable String instanceId) {
        return ApiResult.ok(adminService.getInstance(instanceId));
    }

    /** 修改应用实例：实例标识/插件标识/实例键不可变，启停与默认走独立端点。 */
    @PutMapping("/application-plugin-instances/{instanceId}")
    public ApiResult<ApplicationPluginInstanceDetailResp> update(
            @PathVariable String instanceId,
            @RequestBody UpdateApplicationPluginInstanceReq request) {
        return ApiResult.ok(adminService.update(instanceId, request));
    }

    /** 启用/禁用：只切换 enabled，不触碰插件配置。 */
    @PatchMapping("/application-plugin-instances/{instanceId}/enabled")
    public ApiResult<ApplicationPluginInstanceSummaryResp> setEnabled(
            @PathVariable String instanceId,
            @RequestBody EnableApplicationPluginInstanceReq request) {
        return ApiResult.ok(adminService.setEnabled(instanceId, request.enabled()));
    }

    /** 设置/清除默认应用。 */
    @PatchMapping("/application-plugin-instances/{instanceId}/default")
    public ApiResult<ApplicationPluginInstanceSummaryResp> setDefault(
            @PathVariable String instanceId,
            @RequestBody SetDefaultApplicationPluginInstanceReq request) {
        return ApiResult.ok(adminService.setDefault(instanceId, request.defaultApplication()));
    }

    /** 设置或清除权限系统绑定。 */
    @PatchMapping("/application-plugin-instances/{instanceId}/system")
    public ApiResult<ApplicationPluginInstanceSummaryResp> setSystem(
            @PathVariable String instanceId,
            @RequestBody SetApplicationPermissionSystemReq request) {
        return ApiResult.ok(adminService.setSystem(instanceId, request.systemId()));
    }

    /** 永久删除应用实例。 */
    @DeleteMapping("/application-plugin-instances/{instanceId}")
    public ApiResult<Void> delete(@PathVariable String instanceId) {
        adminService.delete(instanceId);
        return ApiResult.ok();
    }
}
