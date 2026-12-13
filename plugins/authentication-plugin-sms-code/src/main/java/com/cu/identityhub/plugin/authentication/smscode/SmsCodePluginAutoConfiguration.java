package com.cu.identityhub.plugin.authentication.smscode;

import com.cu.identityhub.plugin.authentication.core.host.PluginBootstrap;
import com.cu.identityhub.plugin.authentication.core.host.AuthenticationFailureRecorder;
import com.cu.identityhub.plugin.authentication.core.host.LocalAccountLookup;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * 短信验证码插件的自动装配：宿主只需添加本模块依赖即可获得插件，
 * 缓存与轨迹有效期统一从 {@link PluginBootstrap} 获取。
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
    public SmsCodeSender smsCodeSender(
            ObjectProvider<SmsCodeNotificationSender> notificationSender) {
        return new DelegateSmsCodeSender(new MockSmsCodeSender(),
                notificationSender.getIfAvailable());
    }

    @Bean
    public SmsCodeChallengeStore smsCodeChallengeStore(PluginBootstrap bootstrap) {
        return new CacheSmsCodeChallengeStore(
                bootstrap.cacheFor(SmsCodePlugin.SYSTEM_PLUGIN_SMS_CODE, "v1"));
    }

    /**
     * 创建短信验证码插件并绑定 scoped cache 挑战 Store。
     *
     * @param accountLookup 用户目录
     * @param challengeStore 挑战 Store
     * @param codeGenerator 验证码生成器
     * @param codeHasher 验证码哈希器
     * @param smsCodeSender 发送通道
     * @param phoneNumberNormalizer 手机号规范化器
     * @param bootstrap 宿主引导上下文
     * @return 已初始化的短信验证码插件
     */
    @Bean
    public SmsCodePlugin smsCodePlugin(LocalAccountLookup accountLookup,
                                       AuthenticationFailureRecorder failureRecorder,
                                       SmsCodeChallengeStore challengeStore,
                                       SmsCodeGenerator codeGenerator,
                                       SmsCodeHasher codeHasher,
                                       SmsCodeSender smsCodeSender,
                                       PhoneNumberNormalizer phoneNumberNormalizer,
                                       PluginBootstrap bootstrap) {
        SmsCodePlugin plugin = new SmsCodePlugin(accountLookup, failureRecorder, challengeStore,
                codeGenerator, codeHasher, smsCodeSender, phoneNumberNormalizer);
        plugin.initialize(bootstrap);
        return plugin;
    }
}
