package com.cu.sso.server.admin.permission;

import com.cu.sso.permission.CreatePermissionSystemCommand;
import com.cu.sso.permission.PermissionException;
import com.cu.sso.permission.PermissionSystemErrors;
import com.cu.sso.permission.PermissionSystemService;
import com.cu.sso.permission.PermissionSystemView;
import com.cu.sso.permission.UpdatePermissionSystemCommand;
import com.cu.sso.server.admin.permission.dto.CreatePermissionSystemReq;
import com.cu.sso.server.admin.permission.dto.PermissionSystemResp;
import com.cu.sso.server.admin.permission.dto.UpdatePermissionSystemReq;
import com.cu.sso.server.application.repository.ApplicationPluginInstanceRepository;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 权限系统管理端编排：在权限系统删除前检查应用实例绑定；
 * 库视图在此映射为宿主 Resp，线格式归宿主所有。
 *
 * @author kewen
 * @since 2026-12-10
 */
@Service
public class PermissionSystemAdminService {

    /** 权限系统管理能力。 */
    private final PermissionSystemService permissionSystemService;

    /** 应用实例仓储，用于删除前的绑定检查。 */
    private final ApplicationPluginInstanceRepository applicationRepository;

    public PermissionSystemAdminService(PermissionSystemService permissionSystemService,
                                        ApplicationPluginInstanceRepository applicationRepository) {
        this.permissionSystemService = permissionSystemService;
        this.applicationRepository = applicationRepository;
    }

    /** 返回全部权限系统。 */
    public List<PermissionSystemResp> list() {
        return permissionSystemService.list().stream()
                .map(PermissionSystemAdminService::toResp)
                .toList();
    }

    /** 按 ID 查询权限系统。 */
    public PermissionSystemResp get(long systemId) {
        return toResp(permissionSystemService.get(systemId));
    }

    /** 创建权限系统。 */
    public PermissionSystemResp create(CreatePermissionSystemReq request) {
        CreatePermissionSystemCommand command = request == null ? null
                : new CreatePermissionSystemCommand(request.code(), request.name(), request.description());
        return toResp(permissionSystemService.create(command));
    }

    /** 修改权限系统。 */
    public PermissionSystemResp update(long systemId, UpdatePermissionSystemReq request) {
        UpdatePermissionSystemCommand command = request == null ? null
                : new UpdatePermissionSystemCommand(request.name(), request.description());
        return toResp(permissionSystemService.update(systemId, command));
    }

    /** 启用或禁用权限系统。 */
    public PermissionSystemResp setEnabled(long systemId, boolean enabled) {
        return toResp(permissionSystemService.setEnabled(systemId, enabled));
    }

    /**
     * 删除权限系统；仍被应用实例绑定时拒绝。
     *
     * @param systemId 权限系统 ID
     * @throws PermissionException 应用仍绑定或权限系统自身仍有引用时抛出
     */
    public void delete(long systemId) {
        if (applicationRepository.countBySystemId(systemId) > 0) {
            throw new PermissionException(PermissionSystemErrors.PERMISSION_SYSTEM_HAS_REFERENCES,
                    "systemId", "systemId: APPLICATION_BOUND");
        }
        permissionSystemService.delete(systemId);
    }

    private static PermissionSystemResp toResp(PermissionSystemView view) {
        return new PermissionSystemResp(
                view.id(), view.code(), view.name(), view.description(),
                view.builtin(), view.enabled(), view.createdAt(), view.updatedAt());
    }
}
