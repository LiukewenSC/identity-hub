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

    /**
     * 按用户主键返回用户在权限系统下的全部主体表达式，语义与按工号装载完全一致。
     *
     * <p>用户不存在、已归档、被禁用或被锁定时返回空集；权限系统不存在时与按工号装载同为失败关闭。
     * 供只掌握登录人主键的调用方读取主体（如持有者判定），避免为读主体而装载整份预览。</p>
     *
     * @param systemId 权限系统 ID
     * @param userId   用户主键
     * @return 主体表达式列表，不可用时为空列表
     */
    List<String> listSubjectsByUserId(long systemId, long userId);

    /** 判断用户是否拥有指定功能操作。 */
    boolean hasOperation(long systemId, String employeeNo, String functionCode, String operationCode);

    /**
     * 按用户主键判断用户是否拥有指定功能操作，语义与按工号判定完全一致。
     *
     * @param systemId     权限系统 ID
     * @param userId       用户主键
     * @param functionCode 功能 code
     * @param operationCode 操作码
     * @return 持有该操作时返回 true
     */
    boolean hasOperationByUserId(long systemId, long userId, String functionCode, String operationCode);

    /** 返回用户在该权限系统下允许的全部操作。 */
    List<AllowedOperation> listAllowedOperations(long systemId, String employeeNo);

    /** 返回用户在该权限系统下的授权预览。 */
    PermissionPreview preview(long systemId, String employeeNo);

    /** 按用户主键返回授权预览，供管理端以 ID 查询。 */
    PermissionPreview previewByUserId(long systemId, long userId);

    /** 返回用户在该权限系统下可见的菜单树。 */
    List<MenuNode> filterMenus(long systemId, String employeeNo);
}
