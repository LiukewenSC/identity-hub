package com.cu.identityhub.admin.user;

import com.cu.identityhub.admin.user.dto.CreateUserReq;
import com.cu.identityhub.admin.user.dto.DepartmentAssignmentResp;
import com.cu.identityhub.admin.user.dto.UpdateUserReq;
import com.cu.identityhub.admin.user.dto.UserDetailResp;
import com.cu.identityhub.admin.user.dto.UserPageResp;
import com.cu.identityhub.admin.user.dto.UserSummaryResp;
import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.core.exception.CommonErrors;
import com.cu.identityhub.core.exception.ErrorCategory;
import com.cu.identityhub.host.file.FileErrors;
import com.cu.identityhub.host.file.FileStorageService;
import com.cu.identityhub.host.file.StoreFileCommand;
import com.cu.identityhub.host.file.FileStreamConsumer;
import com.cu.identityhub.host.file.StoredFileView;
import com.cu.identityhub.host.userdirectory.BindAvatarCommand;
import com.cu.identityhub.host.userdirectory.UserAvatarBizType;
import com.cu.identityhub.host.permission.PermissionException;
import com.cu.identityhub.host.permission.PermissionSystemErrors;
import com.cu.identityhub.host.permission.RoleService;
import com.cu.identityhub.kernel.login.store.LoginSessionStore;
import com.cu.identityhub.host.userdirectory.CreateUserCommand;
import com.cu.identityhub.host.userdirectory.LoginFailureService;
import com.cu.identityhub.host.userdirectory.DepartmentAssignment;
import com.cu.identityhub.host.userdirectory.UpdateUserCommand;
import com.cu.identityhub.host.userdirectory.UserDetail;
import com.cu.identityhub.host.userdirectory.UserManagement;
import com.cu.identityhub.host.userdirectory.UserPage;
import com.cu.identityhub.host.userdirectory.UserQuery;
import com.cu.identityhub.host.userdirectory.UserSummary;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;

/**
 * 用户管理服务：把管理端请求转换为 user-directory 命令，并在状态变更时删除登录会话；
 * 库读模型在此映射为宿主 Resp，线格式归宿主所有。
 * user-directory 异常直接上抛，由 GlobalExceptionHandler 统一转换。
 *
 * @author kewen
 * @since 2026-12-08
 */
@Service
public class UserAdminService {

    private final UserManagement userManagement;

    private final LoginSessionStore loginSessionStore;

    /** 角色服务：最后一个内置系统管理员持有者守卫（归档/锁定/禁用前校验）。 */
    private final RoleService roleService;

    /** 登录失败服务：自动锁定解除入口（清截止时间与计数）。 */
    private final LoginFailureService loginFailureService;

    /** 文件存储服务：管理员头像的落盘与取流。 */
    private final FileStorageService fileStorageService;

    public UserAdminService(UserManagement userManagement, LoginSessionStore loginSessionStore, RoleService roleService,
                            LoginFailureService loginFailureService, FileStorageService fileStorageService) {
        this.userManagement = userManagement;
        this.loginSessionStore = loginSessionStore;
        this.roleService = roleService;
        this.loginFailureService = loginFailureService;
        this.fileStorageService = fileStorageService;
    }

    /** 分页查询用户。 */
    public UserPageResp list(UserQuery query) {
        return toPageResp(userManagement.listUsers(query));
    }

    /** 查询用户详情。 */
    public UserDetailResp get(long id) {
        return toDetailResp(userManagement.getUser(id));
    }

    /**
     * 创建用户。
     *
     * @throws BusinessException 主部门缺失时抛出
     */
    public UserDetailResp create(CreateUserReq request) {
        if (request == null || request.primaryDeptId() == null) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "primaryDeptId: REQUIRED");
        }
        return toDetailResp(userManagement.createUser(new CreateUserCommand(
                request.employeeNo(),
                request.username(),
                request.name(),
                request.nickName(),
                request.email(),
                request.phone(),
                request.gender(),
                request.enabled(),
                request.password(),
                request.primaryDeptId(),
                request.partTimeDeptIds(),
                request.dicts())));
    }

    /**
     * 修改用户资料和部门关系。
     *
     * @throws BusinessException 主部门缺失时抛出
     */
    public UserDetailResp update(long id, UpdateUserReq request) {
        if (request == null || request.primaryDeptId() == null) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "primaryDeptId: REQUIRED");
        }
        return toDetailResp(userManagement.updateUser(id, new UpdateUserCommand(
                request.username(),
                request.name(),
                request.nickName(),
                request.email(),
                request.phone(),
                request.gender(),
                request.primaryDeptId(),
                request.partTimeDeptIds(),
                request.dicts())));
    }

    /** 切换启用状态；禁用前先写入用户级撤销时间戳，避免旧会话继续可用。 */
    @Transactional
    public UserDetailResp setEnabled(long id, Boolean enabled) {
        requireFlag(enabled, "enabled");
        if (!enabled) {
            requireNotLastPlatformAdmin(id);
            loginSessionStore.revokeAllForUser(id);
        }
        return toDetailResp(userManagement.setEnabled(id, enabled));
    }

    /** 切换锁定状态；锁定前先写入用户级撤销时间戳，避免旧会话继续可用。 */
    @Transactional
    public UserDetailResp setLocked(long id, Boolean locked) {
        requireFlag(locked, "locked");
        if (locked) {
            requireNotLastPlatformAdmin(id);
            loginSessionStore.revokeAllForUser(id);
        }
        return toDetailResp(userManagement.setLocked(id, locked));
    }

    /** 归档或恢复用户；归档前先写入用户级撤销时间戳，避免旧会话继续可用。 */
    @Transactional
    public UserDetailResp setArchived(long id, Boolean archived) {
        requireFlag(archived, "archived");
        if (archived) {
            requireNotLastPlatformAdmin(id);
            loginSessionStore.revokeAllForUser(id);
        }
        return toDetailResp(userManagement.setArchived(id, archived));
    }

    /**
     * 重置密码。
     *
     * @throws BusinessException 密码为空时抛出
     */
    public void resetPassword(long id, String password) {
        if (password == null || password.isBlank()) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, "password: REQUIRED");
        }
        userManagement.resetPassword(id, password);
    }

    /** 解除自动锁定（失败锁定策略的锁定截止时间）；不影响管理员锁定与启停状态。 */
    public UserDetailResp unlockAutoLock(long id) {
        loginFailureService.unlock(id);
        return toDetailResp(userManagement.getUser(id));
    }

    /**
     * 管理员上传并绑定用户头像：先经文件服务落盘，再以管理员身份绑定
     * （域服务校验文件就绪与业务类型，管理员不受上传者归属限制）。
     *
     * @throws BusinessException 文件类型/大小不符策略、存储失败或用户不存在时抛出
     */
    public UserDetailResp uploadAvatar(long id, MultipartFile file, Long actorUserId) {
        // 先确认用户存在再落盘，避免用户不存在时留下无主头像文件（孤儿对象）。
        userManagement.getUser(id);
        StoredFileView stored;
        try (InputStream content = file.getInputStream()) {
            stored = fileStorageService.store(new StoreFileCommand(
                    content, file.getOriginalFilename(), UserAvatarBizType.USER_AVATAR, actorUserId));
        } catch (IOException e) {
            throw new BusinessException(FileErrors.STORAGE_FAILURE, ErrorCategory.UNAVAILABLE,
                    "upload stream unreadable");
        }
        long actor = actorUserId == null ? 0L : actorUserId;
        return toDetailResp(userManagement.bindAvatar(new BindAvatarCommand(id, stored.id(), actor, true)));
    }

    /**
     * 查询用户头像元数据（取流前用于响应头与条件请求）。
     *
     * @throws BusinessException 用户无头像或头像文件不存在时抛出
     */
    public StoredFileView avatarMetadata(long id) {
        return fileStorageService.getMetadata(requireAvatarFileId(id))
                .orElseThrow(() -> new BusinessException(FileErrors.FILE_NOT_FOUND, ErrorCategory.NOT_FOUND,
                        "file: NOT_FOUND"));
    }

    /** 取用户头像文件 ID；用户无头像时按文件不存在报错。 */
    private long requireAvatarFileId(long id) {
        Long avatarFileId = userManagement.getUser(id).avatarFileId();
        if (avatarFileId == null) {
            throw new BusinessException(FileErrors.FILE_NOT_FOUND, ErrorCategory.NOT_FOUND, "file: NOT_FOUND");
        }
        return avatarFileId;
    }

    /**
     * 回调式读取已解析头像的内容：流由文件服务打开并在回调后关闭，调用方不负责关流。
     * 调用方须先经 {@link #avatarMetadata(long)} 取到文件 ID，本方法不再重复解析，
     * 保证响应头与响应体来自同一次解析结果。
     *
     * @param fileId   头像文件 ID（来自同一次解析的元数据视图）
     * @param consumer 内容消费者
     * @throws BusinessException 存储读取失败时抛出
     * @throws IOException 消费者读写失败时抛出
     */
    public void streamAvatar(long fileId, FileStreamConsumer consumer) throws IOException {
        fileStorageService.read(fileId, consumer);
    }

    /** 切换密码凭据启用状态。 */
    public void setCredentialEnabled(long id, Boolean enabled) {
        requireFlag(enabled, "enabled");
        userManagement.setCredentialEnabled(id, enabled);
    }

    /** 最后持有者守卫：归档/锁定/禁用将使该用户不再是有效持有者，唯一持有者时整单拒绝。 */
    private void requireNotLastPlatformAdmin(long id) {
        if (roleService.isLastPlatformAdminHolder(id)) {
            throw new PermissionException(PermissionSystemErrors.LAST_PLATFORM_ADMIN_PROTECTED,
                    "userId", "userId: LAST_HOLDER_PROTECTED");
        }
    }

    private void requireFlag(Boolean value, String field) {
        if (value == null) {
            throw new BusinessException(CommonErrors.MISSING_PARAMS, field + ": REQUIRED");
        }
    }

    // 库读模型在此转为宿主 Resp：字段一一对应、雪花 ID 注解随 Resp 保留，保证线格式不变。
    private static UserDetailResp toDetailResp(UserDetail detail) {
        List<DepartmentAssignmentResp> departments = detail.departments() == null
                ? List.of()
                : detail.departments().stream().map(UserAdminService::toAssignmentResp).toList();
        return new UserDetailResp(
                detail.id(), detail.employeeNo(), detail.username(), detail.name(), detail.nickName(),
                detail.displayName(), detail.email(), detail.phone(), detail.gender(),
                detail.enabled(), detail.locked(), detail.archived(), departments,
                detail.passwordConfigured(), detail.credentialEnabled(),
                detail.passwordExpiredTime(), detail.accountLockedDeadline(),
                detail.createdAt(), detail.updatedAt(), detail.avatarFileId(),
                detail.dicts() == null ? Map.of() : detail.dicts());
    }

    private static DepartmentAssignmentResp toAssignmentResp(DepartmentAssignment assignment) {
        return new DepartmentAssignmentResp(
                assignment.deptId(), assignment.deptCode(), assignment.deptName(), assignment.primary());
    }

    private static UserSummaryResp toSummaryResp(UserSummary summary) {
        return new UserSummaryResp(
                summary.id(), summary.employeeNo(), summary.username(), summary.name(), summary.nickName(),
                summary.displayName(), summary.email(), summary.phone(), summary.gender(),
                summary.enabled(), summary.locked(), summary.archived(),
                summary.primaryDeptId(), summary.primaryDeptCode(), summary.primaryDeptName(),
                summary.partTimeDeptCount(), summary.avatarFileId());
    }

    private static UserPageResp toPageResp(UserPage page) {
        List<UserSummaryResp> items = page.items() == null
                ? List.of()
                : page.items().stream().map(UserAdminService::toSummaryResp).toList();
        return new UserPageResp(items, page.total(), page.page(), page.size());
    }
}
