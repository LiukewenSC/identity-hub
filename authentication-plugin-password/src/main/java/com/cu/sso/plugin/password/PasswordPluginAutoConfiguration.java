package com.cu.sso.plugin.password;

import com.cu.sso.plugin.core.host.PasswordValidationService;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * 密码认证源插件的自动装配：宿主只需依赖本模块即可获得密码认证能力。
 * 凭据校验仍由宿主实现，插件只负责交互类型与委托调用。
 *
 * @author kewen
 * @since 2026-12-06
 */
@AutoConfiguration
public class PasswordPluginAutoConfiguration {

    /** 装配密码插件。 */
    @Bean
    public PasswordPlugin passwordPlugin(PasswordValidationService passwordValidationService) {
        return new PasswordPlugin(passwordValidationService);
    }
}
