package com.cu.identityhub.host.application;

/**
 * 应用准入角色引用查询：供权限域在删除角色前检查是否存在准入行引用。
 *
 * <p>独立于准入维护服务拆分，避免权限域角色服务与准入授予服务互依赖成环；
 * 本端口只读准入行与权限系统 code，不依赖角色服务。</p>
 *
 * @author kewen
 * @since 2026-12-11
 */
public interface ApplicationAccessReferenceService {

    /**
     * 判断指定权限系统的角色是否仍被任一应用准入行引用（ROLE 或 DEPT_ROLE）。
     *
     * @param systemId 权限系统 ID
     * @param roleCode 角色 code
     * @return 被引用返回 true
     */
    boolean hasRoleAccessReference(long systemId, String roleCode);
}
