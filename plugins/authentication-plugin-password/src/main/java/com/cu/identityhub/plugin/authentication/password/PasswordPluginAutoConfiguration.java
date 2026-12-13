package com.cu.identityhub.plugin.authentication.password;

import com.cu.identityhub.plugin.authentication.core.host.AuthenticationFailureRecorder;
import com.cu.identityhub.plugin.authentication.core.host.LocalAccountLookup;
import com.cu.identityhub.plugin.authentication.core.host.PasswordVerifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * 密码认证源插件的自动装配：宿主只需依赖本模块即可获得密码认证能力。
 * 用户查询与口令校验经宿主回调完成，插件不接触密码哈希。
 *
 * @author kewen
 * @since 2026-12-06
 */
@AutoConfiguration
public class PasswordPluginAutoConfiguration {

    /** 装配密码插件。 */
    @Bean
    public PasswordPlugin passwordPlugin(LocalAccountLookup accountLookup,
                                         PasswordVerifier passwordVerifier,
                                         AuthenticationFailureRecorder failureRecorder) {
        return new PasswordPlugin(accountLookup, passwordVerifier, failureRecorder);
    }
}
