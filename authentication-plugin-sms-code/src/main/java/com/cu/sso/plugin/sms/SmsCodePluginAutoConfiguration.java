package com.cu.sso.plugin.sms;

import com.cu.sso.plugin.core.host.PluginBootstrap;
import com.cu.sso.user.directory.UserDirectory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * 短信验证码插件的自动装配：宿主只需添加本模块依赖即可获得插件，
 * 数据源与轨迹有效期统一从 {@link PluginBootstrap} 获取。
 *
 * @author kewen
 * @since 2026-12-07
 */
@AutoConfiguration
public class SmsCodePluginAutoConfiguration {

    @Bean
    public SmsCodeGenerator smsCodeGenerator() {
        return new SmsCodeGenerator();
    }

    @Bean
    public SmsCodeHasher smsCodeHasher() {
        return new SmsCodeHasher();
    }

    @Bean
    public PhoneNumberNormalizer phoneNumberNormalizer() {
        return new PhoneNumberNormalizer();
    }

    @Bean
    public SmsCodeSender smsCodeSender() {
        return new MockSmsCodeSender();
    }

    @Bean
    public SmsCodeChallengeRepository smsCodeChallengeRepository(PluginBootstrap bootstrap) {
        return new JdbcSmsCodeChallengeRepository(bootstrap.dataSource());
    }

    @Bean
    public SmsCodePlugin smsCodePlugin(UserDirectory userDirectory,
                                       SmsCodeChallengeRepository challengeRepository,
                                       SmsCodeGenerator codeGenerator,
                                       SmsCodeHasher codeHasher,
                                       SmsCodeSender smsCodeSender,
                                       PhoneNumberNormalizer phoneNumberNormalizer,
                                       PluginBootstrap bootstrap) {
        SmsCodePlugin plugin = new SmsCodePlugin(userDirectory, challengeRepository,
                codeGenerator, codeHasher, smsCodeSender, phoneNumberNormalizer);
        plugin.initialize(bootstrap);
        return plugin;
    }
}
