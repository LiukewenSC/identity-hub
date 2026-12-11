package com.cu.identityhub.plugin.application.saml;

import com.cu.identityhub.plugin.application.core.host.ApplicationPluginStateService;
import com.cu.identityhub.plugin.application.core.host.ApplicationUserDirectory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;
import tools.jackson.databind.ObjectMapper;

/**
 * SAML 应用插件自动装配：宿主只增加本模块依赖即可获得 metadata 端点、
 * 通用授权入口的 SAML 插件实现与签名密钥服务。
 *
 * @author kewen
 * @since 2026-12-07
 */
@AutoConfiguration
public class SamlPluginAutoConfiguration {

    /** 解析应用私有配置。 */
    @Bean
    public SamlApplicationConfigParser samlApplicationConfigParser(ObjectMapper objectMapper) {
        return new SamlApplicationConfigParser(objectMapper);
    }

    /** 全局签名密钥；构造时从宿主状态服务加载或生成。 */
    @Bean
    public SamlSigningKeyManager samlSigningKeyManager(ApplicationPluginStateService stateService,
                                                       ObjectMapper objectMapper) {
        return new SamlSigningKeyManager(stateService, objectMapper);
    }

    /** AuthnRequest 解析与校验。 */
    @Bean
    public SamlAuthnRequestParser samlAuthnRequestParser() {
        return new SamlAuthnRequestParser();
    }

    /** SAMLResponse 构造与签名。 */
    @Bean
    public SamlResponseBuilder samlResponseBuilder(SamlSigningKeyManager keyManager) {
        return new SamlResponseBuilder(keyManager);
    }

    /** LogoutRequest 解析与校验。 */
    @Bean
    public SamlLogoutRequestParser samlLogoutRequestParser() {
        return new SamlLogoutRequestParser();
    }

    /** LogoutResponse 构造与签名。 */
    @Bean
    public SamlLogoutResponseBuilder samlLogoutResponseBuilder(SamlSigningKeyManager keyManager) {
        return new SamlLogoutResponseBuilder(keyManager);
    }

    /** SP 发起单点退出的校验与决策。 */
    @Bean
    public SamlLogoutService samlLogoutService(SamlLogoutRequestParser requestParser,
                                               SamlLogoutResponseBuilder responseBuilder,
                                               SamlApplicationConfigParser configParser,
                                               ApplicationUserDirectory userDirectory) {
        return new SamlLogoutService(requestParser, responseBuilder, configParser, userDirectory);
    }

    /** SAML 应用插件 SPI 实现。 */
    @Bean
    public SamlApplicationPlugin samlApplicationPlugin(SamlApplicationConfigParser configParser,
                                                       SamlAuthnRequestParser authnRequestParser,
                                                       SamlResponseBuilder responseBuilder,
                                                       ApplicationUserDirectory userDirectory,
                                                       SamlLogoutService logoutService) {
        return new SamlApplicationPlugin(configParser, authnRequestParser, responseBuilder, userDirectory, logoutService);
    }

    /** IdP metadata 端点。 */
    @Bean
    public SamlMetadataController samlMetadataController(SamlSigningKeyManager keyManager) {
        return new SamlMetadataController(keyManager);
    }
}
