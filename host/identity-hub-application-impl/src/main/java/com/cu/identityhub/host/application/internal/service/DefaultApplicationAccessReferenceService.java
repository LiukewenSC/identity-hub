package com.cu.identityhub.host.application.internal.service;

import com.cu.identityhub.host.application.ApplicationAccessReferenceService;
import com.cu.identityhub.host.application.internal.repository.ApplicationAccessGrantRepository;
import com.cu.identityhub.host.permission.PermissionSystemService;

/**
 * 应用准入角色引用查询实现：只读准入行与权限系统 code，不依赖角色服务。
 *
 * @author kewen
 * @since 2026-12-11
 */
public class DefaultApplicationAccessReferenceService implements ApplicationAccessReferenceService {

    /** 准入行仓储。 */
    private final ApplicationAccessGrantRepository accessRepository;

    /** 权限系统服务。 */
    private final PermissionSystemService permissionSystemService;

    public DefaultApplicationAccessReferenceService(ApplicationAccessGrantRepository accessRepository,
                                                    PermissionSystemService permissionSystemService) {
        this.accessRepository = accessRepository;
        this.permissionSystemService = permissionSystemService;
    }

    @Override
    public boolean hasRoleAccessReference(long systemId, String roleCode) {
        // 系统不存在视为无引用（角色删除流程已先行校验系统存在性）。
        String systemCode;
        try {
            systemCode = permissionSystemService.get(systemId).code();
        } catch (RuntimeException e) {
            return false;
        }
        return accessRepository.existsRoleReference(systemCode, roleCode);
    }
}
