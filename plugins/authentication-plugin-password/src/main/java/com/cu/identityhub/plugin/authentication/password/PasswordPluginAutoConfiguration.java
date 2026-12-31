package com.cu.identityhub.plugin.authentication.password;

import com.cu.identityhub.crypto.AsymmetricEncryptionService;
import com.cu.identityhub.plugin.authentication.core.host.AuthenticationFailureRecorder;
import com.cu.identityhub.plugin.authentication.core.host.LocalAccountLookup;
import com.cu.identityhub.plugin.authentication.core.host.PasswordVerifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;
import tools.jackson.databind.ObjectMapper;

/**
 * 密码认证源插件的自动装配：宿主只需依赖本模块即可获得密码认证能力。
 * 用户查询与口令校验经宿主回调完成，凭据信封解密直接使用统一加密基础契约。
 *
 * @author kewen
 * @since 2026-12-06
 */
@AutoConfiguration
public class PasswordPluginAutoConfiguration {

    /**
     * 装配密码插件。
     *
     * @param accountLookup    本地账号查找回调
     * @param passwordVerifier 口令校验回调
     * @param failureRecorder  登录失败上报回调
     * @param encryptionService 统一非对称解密契约
     * @param objectMapper     JSON 解析器
     * @return 密码认证插件
     */
    @Bean
    public PasswordPlugin passwordPlugin(LocalAccountLookup accountLookup,
                                         PasswordVerifier passwordVerifier,
                                         AuthenticationFailureRecorder failureRecorder,
                                         AsymmetricEncryptionService encryptionService,
                                         ObjectMapper objectMapper) {
        return new PasswordPlugin(accountLookup, passwordVerifier, failureRecorder,
                encryptionService, objectMapper);
    }
}
