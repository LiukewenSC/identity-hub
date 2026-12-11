package com.cu.identityhub.host.userdirectory;

/**
 * 密码凭据管理接口：管理端创建用户、重置密码和切换密码登录开关时使用。
 *
 * <p>密码只以哈希形式落库，调用方不得把明文密码写入日志或响应。</p>
 *
 * @author kewen
 * @since 2026-12-08
 */
public interface PasswordCredentialManager {

    /** 设置或重置用户密码；用户没有凭据记录时自动创建。 */
    void setPassword(long userId, String rawPassword);

    /** 启用或停用密码凭据；用户没有凭据记录时自动创建空密码凭据。 */
    void setEnabled(long userId, boolean enabled);

    /**
     * 校验口令：哈希只在用户目录内读取与比对，调用方只得到结论。
     *
     * @param userId      用户数字 ID
     * @param rawPassword 明文口令，可空（空视为不匹配）
     * @return 校验结论
     */
    PasswordVerificationResult verifyPassword(long userId, String rawPassword);
}
