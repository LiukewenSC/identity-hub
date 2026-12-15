package com.cu.identityhub.admin.user;

import com.cu.identityhub.admin.user.dto.ArchiveUserReq;
import com.cu.identityhub.admin.user.dto.CreateUserReq;
import com.cu.identityhub.admin.user.dto.CredentialEnabledReq;
import com.cu.identityhub.admin.user.dto.EnableUserReq;
import com.cu.identityhub.admin.user.dto.LockUserReq;
import com.cu.identityhub.admin.user.dto.ResetPasswordReq;
import com.cu.identityhub.admin.user.dto.UpdateUserReq;
import com.cu.identityhub.admin.user.dto.UserDetailResp;
import com.cu.identityhub.admin.user.dto.UserPageResp;
import com.cu.identityhub.core.web.ApiResult;
import com.cu.identityhub.host.audit.AuditActions;
import com.cu.identityhub.host.audit.AuditCategory;
import com.cu.identityhub.host.audit.Audited;
import com.cu.identityhub.admin.file.ImageFileResponses;
import com.cu.identityhub.admin.security.AdminSessionFilter;
import com.cu.identityhub.host.file.StoredFileView;
import com.cu.identityhub.host.userdirectory.UserQuery;
import com.cu.identityhub.admin.security.AdminFunction;
import com.cu.identityhub.kernel.internalclient.InternalAppSession;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
 * 用户管理接口：列表、详情、创建、修改、启停、锁定、归档、密码和凭据开关。
 * 所有请求由 AdminSessionFilter 保护，响应不返回密码材料。
 *
 * @author kewen
 * @since 2026-12-08
 */
@RestController
@RequestMapping("/api/admin/v1")
public class UserAdminController {

    private final UserAdminService adminService;

    public UserAdminController(UserAdminService adminService) {
        this.adminService = adminService;
    }

    /** 分页查询用户；默认排除已归档用户。 */
    @GetMapping("/users")
    @AdminFunction(function = "user", operation = "read")
    public ApiResult<UserPageResp> list(@RequestParam(required = false) String keyword,
                                    @RequestParam(required = false) Long deptId,
                                    @RequestParam(defaultValue = "true") boolean includeDescendants,
                                    @RequestParam(required = false) Boolean primaryOnly,
                                    @RequestParam(required = false) Boolean enabled,
                                    @RequestParam(required = false) Boolean locked,
                                    @RequestParam(required = false) Boolean archived,
                                    @RequestParam(required = false) Integer page,
                                    @RequestParam(required = false) Integer size) {
        return ApiResult.ok(adminService.list(new UserQuery(
                keyword, deptId, includeDescendants, primaryOnly, enabled, locked, archived, page, size)));
    }

    /** 查询用户详情，包含部门关系和凭据状态。 */
    @GetMapping("/users/{id}")
    @AdminFunction(function = "user", operation = "read")
    public ApiResult<UserDetailResp> get(@PathVariable long id) {
        return ApiResult.ok(adminService.get(id));
    }

    /** 创建用户；初始密码可选。 */
    @PostMapping("/users")
    @Audited(action = "admin.user.created", targetType = "USER")
    @AdminFunction(function = "user", operation = "create")
    public ApiResult<UserDetailResp> create(@RequestBody CreateUserReq request) {
        return ApiResult.ok(adminService.create(request));
    }

    /** 修改用户资料和部门关系；工号不可修改。 */
    @PutMapping("/users/{id}")
    @Audited(action = "admin.user.updated", targetType = "USER")
    @AdminFunction(function = "user", operation = "update")
    public ApiResult<UserDetailResp> update(@PathVariable long id, @RequestBody UpdateUserReq request) {
        return ApiResult.ok(adminService.update(id, request));
    }

    /** 启用或禁用用户；禁用会立即删除已有登录会话。 */
    @PatchMapping("/users/{id}/enabled")
    @Audited(action = "admin.user.enabled", targetType = "USER")
    @AdminFunction(function = "user", operation = "enable")
    public ApiResult<UserDetailResp> setEnabled(@PathVariable long id, @RequestBody EnableUserReq request) {
        return ApiResult.ok(adminService.setEnabled(id, request.enabled()));
    }

    /** 锁定或解锁用户；锁定会立即删除已有登录会话。 */
    @PatchMapping("/users/{id}/locked")
    @Audited(action = "admin.user.locked", targetType = "USER")
    @AdminFunction(function = "user", operation = "lock")
    public ApiResult<UserDetailResp> setLocked(@PathVariable long id, @RequestBody LockUserReq request) {
        return ApiResult.ok(adminService.setLocked(id, request.locked()));
    }

    /** 归档或恢复用户；归档会立即删除已有登录会话。 */
    @PatchMapping("/users/{id}/archived")
    @Audited(action = "admin.user.archived", targetType = "USER")
    @AdminFunction(function = "user", operation = "archive")
    public ApiResult<UserDetailResp> setArchived(@PathVariable long id, @RequestBody ArchiveUserReq request) {
        return ApiResult.ok(adminService.setArchived(id, request.archived()));
    }

    /** 重置密码；只保存哈希，不回显密码。 */
    @PutMapping("/users/{id}/password")
    @Audited(action = "admin.user.password_reset", targetType = "USER")
    @AdminFunction(function = "user", operation = "reset-password")
    public ApiResult<Void> resetPassword(@PathVariable long id, @RequestBody ResetPasswordReq request) {
        adminService.resetPassword(id, request.password());
        return ApiResult.ok();
    }

    /** 解除自动锁定（失败锁定）；不影响管理员锁定开关。 */
    @PatchMapping("/users/{id}/auto-lock/unlock")
    @Audited(action = AuditActions.SESSION_UNLOCKED, targetType = "USER",
            category = AuditCategory.SESSION)
    @AdminFunction(function = "user", operation = "unlock")
    public ApiResult<UserDetailResp> unlockAutoLock(@PathVariable long id) {
        return ApiResult.ok(adminService.unlockAutoLock(id));
    }

    /**
     * 管理员上传并绑定用户头像。文件只经后端服务流转，响应返回更新后的用户详情（含头像引用）。
     */
    @PostMapping(value = "/users/{id}/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Audited(action = "admin.user.avatar_updated", targetType = "USER")
    @AdminFunction(function = "user", operation = "update")
    public ApiResult<UserDetailResp> uploadAvatar(@PathVariable long id,
                                                  @RequestParam("file") MultipartFile file,
                                                  HttpServletRequest request) {
        InternalAppSession session = (InternalAppSession) request.getAttribute(
                AdminSessionFilter.SESSION_ATTRIBUTE);
        Long actorUserId = session == null ? null : session.getUserId();
        return ApiResult.ok(adminService.uploadAvatar(id, file, actorUserId));
    }

    /** 取回用户头像图片（位图内联，支持 ETag 条件请求）。 */
    @GetMapping("/users/{id}/avatar")
    @AdminFunction(function = "user", operation = "read")
    public ResponseEntity<StreamingResponseBody> avatar(@PathVariable long id, HttpServletRequest request) {
        StoredFileView metadata = adminService.avatarMetadata(id);
        return ImageFileResponses.imageResponse(metadata, outputStream -> {
            adminService.streamAvatar(metadata.id(), (file, input) -> input.transferTo(outputStream));
            outputStream.flush();
        }, request);
    }

    /** 启用或停用密码凭据；不影响邮箱、短信和外部认证。 */
    @PatchMapping("/users/{id}/credential-enabled")
    @Audited(action = "admin.user.credential_enabled", targetType = "USER")
    @AdminFunction(function = "user", operation = "credential-enable")
    public ApiResult<Void> setCredentialEnabled(@PathVariable long id,
                                                @RequestBody CredentialEnabledReq request) {
        adminService.setCredentialEnabled(id, request.enabled());
        return ApiResult.ok();
    }
}
