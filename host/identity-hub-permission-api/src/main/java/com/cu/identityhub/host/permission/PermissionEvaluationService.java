package com.cu.identityhub.host.permission;

import java.util.List;

/**
 * 授权判定能力：主体装载、操作判定、菜单过滤和预览。
 *
 * @author kewen
 * @since 2026-12-10
 */
public interface PermissionEvaluationService {

    /** 返回用户在权限系统下的全部主体表达式。 */
    List<String> listSubjects(long systemId, String employeeNo);

    /** 判断用户是否拥有指定功能操作。 */
    boolean hasOperation(long systemId, String employeeNo, String functionCode, String operationCode);

    /** 返回用户在该权限系统下允许的全部操作。 */
    List<AllowedOperation> listAllowedOperations(long systemId, String employeeNo);

    /** 返回用户在该权限系统下的授权预览。 */
    PermissionPreview preview(long systemId, String employeeNo);

    /** 按用户主键返回授权预览，供管理端以 ID 查询。 */
    PermissionPreview previewByUserId(long systemId, long userId);

    /** 返回用户在该权限系统下可见的菜单树。 */
    List<MenuNode> filterMenus(long systemId, String employeeNo);
}
