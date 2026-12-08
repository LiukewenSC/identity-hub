package com.cu.sso.plugin.email;

import com.cu.sso.plugin.core.host.PluginBootstrap;
import com.cu.sso.user.directory.UserDirectory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * 邮箱验证码插件的自动装配：宿主只需添加本模块依赖即可获得插件，
 * 缓存与轨迹有效期统一从 {@link PluginBootstrap} 获取。
 *
 * @author kewen
 * @since 2026-12-07
 */
@AutoConfiguration
public class EmailCodePluginAutoConfiguration {

    @Bean
    public EmailCodeGenerator emailCodeGenerator() {
        return new EmailCodeGenerator();
    }

    @Bean
    public EmailCodeHasher emailCodeHasher() {
        return new EmailCodeHasher();
    }

    @Bean
    public EmailCodeSender emailCodeSender() {
        return new SmtpEmailCodeSender();
    }

    @Bean
    public EmailCodeChallengeStore emailCodeChallengeStore(PluginBootstrap bootstrap) {
        return new CacheEmailCodeChallengeStore(
                bootstrap.cacheFor("system_plugin_email_code", "v1"));
    }

    /** 组装邮箱验证码插件，并把宿主共享上下文注入插件实例。 */
    @Bean
    public EmailCodePlugin emailCodePlugin(UserDirectory userDirectory,
                                           EmailCodeChallengeStore challengeStore,
                                           EmailCodeGenerator codeGenerator,
                                           EmailCodeHasher codeHasher,
                                           EmailCodeSender emailCodeSender,
                                           PluginBootstrap bootstrap) {
        EmailCodePlugin plugin = new EmailCodePlugin(userDirectory, challengeStore,
                codeGenerator, codeHasher, emailCodeSender);
        plugin.initialize(bootstrap);
        return plugin;
    }
}
