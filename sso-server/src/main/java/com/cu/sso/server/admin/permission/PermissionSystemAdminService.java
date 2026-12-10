package com.cu.sso.server.admin.permission;

import com.cu.sso.permission.CreatePermissionSystemCommand;
import com.cu.sso.permission.PermissionException;
import com.cu.sso.permission.PermissionSystemErrors;
import com.cu.sso.permission.PermissionSystemService;
import com.cu.sso.permission.PermissionSystemView;
import com.cu.sso.permission.UpdatePermissionSystemCommand;
import com.cu.sso.server.application.repository.ApplicationPluginInstanceRepository;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 权限系统管理端编排：在权限系统删除前检查应用实例绑定。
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
    public List<PermissionSystemView> list() {
        return permissionSystemService.list();
    }

    /** 按 ID 查询权限系统。 */
    public PermissionSystemView get(long systemId) {
        return permissionSystemService.get(systemId);
    }

    /** 创建权限系统。 */
    public PermissionSystemView create(CreatePermissionSystemCommand command) {
        return permissionSystemService.create(command);
    }

    /** 修改权限系统。 */
    public PermissionSystemView update(long systemId, UpdatePermissionSystemCommand command) {
        return permissionSystemService.update(systemId, command);
    }

    /** 启用或禁用权限系统。 */
    public PermissionSystemView setEnabled(long systemId, boolean enabled) {
        return permissionSystemService.setEnabled(systemId, enabled);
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
}
