package com.cu.identityhub.host.userdirectory;

/**
 * 全局用户策略服务：读取与整组更新密码强度、有效期和失败锁定参数。
 * 策略以用户域通用配置键值保存，键缺失时返回代码默认值。
 *
 * @author kewen
 * @since 2026-12-12
 */
public interface UserPolicyService {

    /**
     * 读取当前生效的用户策略。
     *
     * @return 策略视图（已应用默认值补齐）
     */
    UserPolicy getPolicy();

    /**
     * 整组校验并写入用户策略。
     *
     * @param command 策略更新命令
     * @return 写入后的策略视图
     */
    UserPolicy updatePolicy(UpdateUserPolicyCommand command);
}
