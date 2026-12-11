package com.cu.identityhub.host.application;

import java.util.List;
import java.util.Map;

/**
 * 应用准入判定能力：在 SSO 签发协议凭据之前按准入行判定当前登录人能否进入应用。
 *
 * <p>失败关闭：无命中即拒绝。系统应用特判——管理端应用要求持有内置系统管理员角色，
 * 用户端应用任意已认证用户可进入；普通应用按其准入行判定，管理员角色不豁免。</p>
 *
 * @author kewen
 * @since 2026-12-11
 */
public interface ApplicationAccessDecisionService {

    /**
     * 判定单个应用的准入。
     *
     * @param applicationPluginInstanceId 应用实例业务标识
     * @param employeeNo                  当前登录人工号（未认证或为空视为无命中）
     * @return 允许进入返回 true
     */
    boolean canAccess(String applicationPluginInstanceId, String employeeNo);

    /**
     * 批量判定多个应用的准入（按绑定系统分组装载主体，避免逐应用查库）。
     *
     * @param applicationPluginInstanceIds 应用实例业务标识集合
     * @param employeeNo                   当前登录人工号
     * @return 实例标识到是否允许的映射，未知实例值为 false
     */
    Map<String, Boolean> evaluateAll(List<String> applicationPluginInstanceIds, String employeeNo);
}
