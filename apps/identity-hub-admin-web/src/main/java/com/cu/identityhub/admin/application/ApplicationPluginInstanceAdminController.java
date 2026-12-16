package com.cu.identityhub.admin.application;

import com.cu.identityhub.admin.application.dto.ApplicationPluginCatalogItemResp;
import com.cu.identityhub.admin.application.dto.ApplicationPluginInstanceDetailResp;
import com.cu.identityhub.admin.application.dto.ApplicationPluginInstanceSummaryResp;
import com.cu.identityhub.admin.application.dto.CreateApplicationPluginInstanceReq;
import com.cu.identityhub.admin.application.dto.EnableApplicationPluginInstanceReq;
import com.cu.identityhub.admin.application.dto.SetApplicationPermissionSystemReq;
import com.cu.identityhub.admin.application.dto.UpdateApplicationPluginInstanceReq;
import com.cu.identityhub.admin.security.AdminSessionFilter;
import com.cu.identityhub.admin.file.ImageFileResponses;
import com.cu.identityhub.admin.file.ResolvedIconImage;
import com.cu.identityhub.core.web.ApiResult;
import com.cu.identityhub.host.audit.Audited;
import com.cu.identityhub.host.file.StoredFileView;
import com.cu.identityhub.kernel.internalclient.InternalAppSession;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import com.cu.identityhub.admin.security.AdminFunction;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

/**
 * 应用实例管理接口：应用插件目录、列表、创建、详情、修改、启用/禁用和删除。
 * 所有请求由管理登录会话保护，响应不返回原始 attributes 或密钥值。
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
    @AdminFunction(function = "application-instance", operation = "read")
    public ApiResult<List<ApplicationPluginCatalogItemResp>> listPlugins() {
        return ApiResult.ok(adminService.listPlugins());
    }

    /** 管理列表：包含普通禁用实例，排除系统应用，不返回配置值。 */
    @GetMapping("/application-plugin-instances")
    @AdminFunction(function = "application-instance", operation = "read")
    public ApiResult<List<ApplicationPluginInstanceSummaryResp>> listInstances() {
        return ApiResult.ok(adminService.listInstances());
    }

    /** 系统应用列表：只返回管理端与用户端系统应用，供系统应用授权页读取。 */
    @GetMapping("/system-application-instances")
    @AdminFunction(function = "system-application-access", operation = "read")
    public ApiResult<List<ApplicationPluginInstanceSummaryResp>> listSystemInstances() {
        return ApiResult.ok(adminService.listSystemInstances());
    }

    /** 创建应用实例：宿主字段 + schema 驱动的 configValues。 */
    @PostMapping("/application-plugin-instances")
    @Audited(action = "admin.application_instance.created", targetType = "APPLICATION_INSTANCE")
    @AdminFunction(function = "application-instance", operation = "create")
    public ApiResult<ApplicationPluginInstanceDetailResp> create(
            @RequestBody CreateApplicationPluginInstanceReq request) {
        return ApiResult.ok(adminService.create(request));
    }

    /** 详情：只返回 schema 声明的非密钥字段值和密钥 configured 状态。 */
    @GetMapping("/application-plugin-instances/{instanceId}")
    @AdminFunction(function = "application-instance", operation = "read")
    public ApiResult<ApplicationPluginInstanceDetailResp> get(@PathVariable String instanceId) {
        return ApiResult.ok(adminService.getInstance(instanceId));
    }

    /** 修改应用实例：实例标识/插件标识/实例键不可变，启停走独立端点。 */
    @PutMapping("/application-plugin-instances/{instanceId}")
    @Audited(action = "admin.application_instance.updated", targetType = "APPLICATION_INSTANCE",
            targetIdParam = "instanceId")
    @AdminFunction(function = "application-instance", operation = "update")
    public ApiResult<ApplicationPluginInstanceDetailResp> update(
            @PathVariable String instanceId,
            @RequestBody UpdateApplicationPluginInstanceReq request) {
        return ApiResult.ok(adminService.update(instanceId, request));
    }

    /** 启用/禁用：只切换 enabled，不触碰插件配置。 */
    @PatchMapping("/application-plugin-instances/{instanceId}/enabled")
    @Audited(action = "admin.application_instance.enabled", targetType = "APPLICATION_INSTANCE",
            targetIdParam = "instanceId")
    @AdminFunction(function = "application-instance", operation = "enable")
    public ApiResult<ApplicationPluginInstanceSummaryResp> setEnabled(
            @PathVariable String instanceId,
            @RequestBody EnableApplicationPluginInstanceReq request) {
        return ApiResult.ok(adminService.setEnabled(instanceId, request.enabled()));
    }

    /** 设置或清除权限系统绑定。 */
    @PatchMapping("/application-plugin-instances/{instanceId}/system")
    @Audited(action = "admin.application_instance.system_binding_changed",
            targetType = "APPLICATION_INSTANCE", targetIdParam = "instanceId")
    @AdminFunction(function = "application-instance", operation = "bind-system")
    public ApiResult<ApplicationPluginInstanceSummaryResp> setSystem(
            @PathVariable String instanceId,
            @RequestBody SetApplicationPermissionSystemReq request) {
        return ApiResult.ok(adminService.setSystem(instanceId, request.systemId()));
    }

    /**
     * 上传并绑定应用图标。文件只经后端服务流转，响应返回更新后的实例详情（含图标引用）。
     */
    @PostMapping(value = "/application-plugin-instances/{instanceId}/icon",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Audited(action = "admin.application_instance.icon_updated", targetType = "APPLICATION_INSTANCE",
            targetIdParam = "instanceId")
    @AdminFunction(function = "application-instance", operation = "update")
    public ApiResult<ApplicationPluginInstanceDetailResp> uploadIcon(
            @PathVariable String instanceId,
            @RequestParam("file") MultipartFile file,
            HttpServletRequest request) {
        InternalAppSession session = (InternalAppSession) request.getAttribute(
                AdminSessionFilter.SESSION_ATTRIBUTE);
        Long actorUserId = session == null ? null : session.getUserId();
        return ApiResult.ok(adminService.uploadIcon(instanceId, file, actorUserId));
    }

    /** 清除应用图标引用（旧图标文件由域服务在提交后回收）。 */
    @DeleteMapping("/application-plugin-instances/{instanceId}/icon")
    @Audited(action = "admin.application_instance.icon_cleared", targetType = "APPLICATION_INSTANCE",
            targetIdParam = "instanceId")
    @AdminFunction(function = "application-instance", operation = "update")
    public ApiResult<ApplicationPluginInstanceDetailResp> clearIcon(@PathVariable String instanceId) {
        return ApiResult.ok(adminService.clearIcon(instanceId));
    }

    /** 取回应用有效图片（自定义优先、插件默认兜底，位图内联，支持 ETag 条件请求）；两者皆无时返回 404。 */
    @GetMapping("/application-plugin-instances/{instanceId}/icon")
    @AdminFunction(function = "application-instance", operation = "read")
    public ResponseEntity<StreamingResponseBody> icon(@PathVariable String instanceId,
                                                      HttpServletRequest request) {
        ResolvedIconImage resolved = adminService.resolveIcon(instanceId);
        StoredFileView metadata = resolved.metadata();
        return ImageFileResponses.imageResponse(metadata, outputStream -> {
            if (resolved.isPluginDefault()) {
                outputStream.write(resolved.pluginDefaultBytes());
            } else {
                adminService.streamIcon(metadata.id(), (file, input) -> input.transferTo(outputStream));
            }
            outputStream.flush();
        }, request);
    }

    /** 永久删除应用实例。 */
    @DeleteMapping("/application-plugin-instances/{instanceId}")
    @Audited(action = "admin.application_instance.deleted", targetType = "APPLICATION_INSTANCE",
            targetIdParam = "instanceId")
    @AdminFunction(function = "application-instance", operation = "delete")
    public ApiResult<Void> delete(@PathVariable String instanceId) {
        adminService.delete(instanceId);
        return ApiResult.ok();
    }
}
