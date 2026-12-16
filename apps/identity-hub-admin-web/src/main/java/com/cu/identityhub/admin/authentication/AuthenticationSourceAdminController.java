package com.cu.identityhub.admin.authentication;

import com.cu.identityhub.admin.authentication.dto.AuthenticationSourceDetailResp;
import com.cu.identityhub.admin.authentication.dto.AuthenticationSourceSummaryResp;
import com.cu.identityhub.admin.authentication.dto.CreateAuthenticationSourceReq;
import com.cu.identityhub.admin.authentication.dto.EnableAuthenticationSourceReq;
import com.cu.identityhub.admin.authentication.dto.PluginCatalogItemResp;
import com.cu.identityhub.admin.authentication.dto.UpdateAuthenticationSourceReq;
import com.cu.identityhub.admin.file.ImageFileResponses;
import com.cu.identityhub.admin.file.ResolvedIconImage;
import com.cu.identityhub.admin.security.AdminSessionFilter;
import com.cu.identityhub.core.web.ApiResult;
import com.cu.identityhub.host.audit.Audited;
import com.cu.identityhub.host.file.StoredFileView;
import com.cu.identityhub.admin.security.AdminFunction;
import com.cu.identityhub.kernel.internalclient.InternalAppSession;
import jakarta.servlet.http.HttpServletRequest;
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

    /**
     * 上传并绑定认证源图标。文件只经后端服务流转，响应返回更新后的实例详情（含图标引用）。
     */
    @PostMapping(value = "/authentication-sources/{instanceId}/icon",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Audited(action = "admin.auth_source.icon_updated", targetType = "AUTH_SOURCE",
            targetIdParam = "instanceId")
    @AdminFunction(function = "authentication-source", operation = "update")
    public ApiResult<AuthenticationSourceDetailResp> uploadIcon(
            @PathVariable String instanceId,
            @RequestParam("file") MultipartFile file,
            HttpServletRequest request) {
        InternalAppSession session = (InternalAppSession) request.getAttribute(
                AdminSessionFilter.SESSION_ATTRIBUTE);
        Long actorUserId = session == null ? null : session.getUserId();
        return ApiResult.ok(adminService.uploadIcon(instanceId, file, actorUserId));
    }

    /** 清除认证源图标引用（旧图标文件由域服务在提交后回收）。 */
    @DeleteMapping("/authentication-sources/{instanceId}/icon")
    @Audited(action = "admin.auth_source.icon_cleared", targetType = "AUTH_SOURCE",
            targetIdParam = "instanceId")
    @AdminFunction(function = "authentication-source", operation = "update")
    public ApiResult<AuthenticationSourceDetailResp> clearIcon(@PathVariable String instanceId) {
        return ApiResult.ok(adminService.clearIcon(instanceId));
    }

    /** 取回认证源有效图片（自定义优先、插件默认兜底，位图内联，支持 ETag 条件请求）；两者皆无时返回 404。 */
    @GetMapping("/authentication-sources/{instanceId}/icon")
    @AdminFunction(function = "authentication-source", operation = "read")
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
