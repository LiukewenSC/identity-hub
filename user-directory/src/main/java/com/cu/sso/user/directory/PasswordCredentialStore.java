package com.cu.sso.user.directory;

import java.util.Optional;

/**
 * 密码凭据读取接口：仅供密码认证插件使用。
 *
 * <p>密码哈希暂存在 user-directory 中，因此通过独立接口暴露；
 * 后续若把凭据迁入密码插件私有表，可删除本接口而不影响身份目录。</p>
 *
 * @author kewen
 * @since 2026-12-06
 */
public interface PasswordCredentialStore {

    /** 按用户 UUID 读取密码凭据；不存在返回空。 */
    Optional<PasswordCredential> findByUserUuid(String userUuid);
}
