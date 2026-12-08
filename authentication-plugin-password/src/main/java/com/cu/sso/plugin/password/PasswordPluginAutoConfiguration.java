package com.cu.sso.plugin.password;

import com.cu.sso.user.directory.PasswordCredentialStore;
import com.cu.sso.user.directory.UserDirectory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 密码认证源插件的自动装配：宿主只需依赖本模块即可获得密码认证能力。
 * 用户查询、密码凭据和哈希校验能力由 user-directory 提供。
 *
 * @author kewen
 * @since 2026-12-06
 */
@AutoConfiguration
public class PasswordPluginAutoConfiguration {

    /** 装配密码插件。 */
    @Bean
    public PasswordPlugin passwordPlugin(UserDirectory userDirectory,
                                         PasswordCredentialStore passwordCredentialStore,
                                         PasswordEncoder passwordEncoder) {
        return new PasswordPlugin(userDirectory, passwordCredentialStore, passwordEncoder);
    }
}
