package com.cu.identityhub.plugin.application.oidc;

import com.cu.identityhub.plugin.application.core.host.ApplicationPluginBootstrap;
import com.cu.identityhub.plugin.application.core.host.ApplicationPluginStateService;
import com.cu.identityhub.plugin.application.core.host.ApplicationUserDirectory;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2ApplicationConfigParser;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2ProtocolSupport;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2TokenEndpointService;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2UserInfoService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;
import tools.jackson.databind.ObjectMapper;

/**
 * OIDC 应用插件自动装配：依赖 OAuth2 插件的授权码/token 支持，
 * 额外注册 discovery、JWKS、id_token、token 与 userinfo 端点。
 *
 * @author kewen
 * @since 2026-12-07
 */
@AutoConfiguration
public class OidcPluginAutoConfiguration {

    /** 启动配置回退诊断日志；只记录配置键与异常类型。 */
    private static final Logger log = LoggerFactory.getLogger(OidcPluginAutoConfiguration.class);

    /** OIDC 应用配置解析器。 */
    @Bean
    public OidcApplicationConfigParser oidcApplicationConfigParser(OAuth2ApplicationConfigParser oauth2ConfigParser,
                                                                   ObjectMapper objectMapper) {
        return new OidcApplicationConfigParser(oauth2ConfigParser, objectMapper);
    }

    /**
     * id_token 客户端验签器（装配例外：宿主内核内部应用回环登录经此 Bean 验签，
     * discovery/JWKS 的拉取与 RS256 校验实现位于本插件，内核不直接使用 Nimbus 类型）。
     */
    @Bean
    public OidcIdTokenVerifier oidcIdTokenVerifier(ObjectMapper objectMapper) {
        return new OidcIdTokenVerifier(objectMapper);
    }

    /** OIDC 授权请求解析器。 */
    @Bean
    public OidcAuthorizationRequestParser oidcAuthorizationRequestParser(OidcApplicationConfigParser configParser) {
        return new OidcAuthorizationRequestParser(configParser);
    }

    /** RSA 签名密钥集；构造时从宿主状态服务加载或生成。 */
    @Bean
    public OidcSigningKeyManager oidcSigningKeyManager(ApplicationPluginStateService stateService,
                                                       ObjectMapper objectMapper) {
        return new OidcSigningKeyManager(stateService, objectMapper);
    }

    /** OIDC token 服务。 */
    @Bean
    public OidcTokenService oidcTokenService(OAuth2TokenEndpointService tokenEndpointService,
                                             OAuth2ProtocolSupport protocolSupport,
                                             OidcSigningKeyManager keyManager,
                                             ApplicationUserDirectory applicationUserDirectory,
                                             ObjectMapper objectMapper,
                                             ApplicationPluginBootstrap bootstrap) {
        return new OidcTokenService(
                tokenEndpointService,
                protocolSupport,
                keyManager,
                applicationUserDirectory,
                objectMapper,
                intSetting(bootstrap, "id-token-ttl-seconds", 300));
    }

    /** RP 发起登出的协议校验与决策服务。 */
    @Bean
    public OidcLogoutService oidcLogoutService(OidcSigningKeyManager keyManager,
                                               OidcApplicationConfigParser configParser,
                                               ApplicationUserDirectory applicationUserDirectory) {
        return new OidcLogoutService(keyManager, configParser, applicationUserDirectory);
    }

    /** OIDC 应用插件 SPI 实现。 */
    @Bean
    public OidcApplicationPlugin oidcApplicationPlugin(OAuth2ProtocolSupport protocolSupport,
                                                       OidcAuthorizationRequestParser authorizationRequestParser,
                                                       OidcApplicationConfigParser configParser,
                                                       ObjectMapper objectMapper,
                                                       OidcLogoutService logoutService,
                                                       ApplicationPluginBootstrap bootstrap) {
        OidcApplicationPlugin plugin = new OidcApplicationPlugin(
                protocolSupport, authorizationRequestParser, configParser, objectMapper, logoutService);
        plugin.initialize(bootstrap);
        return plugin;
    }

    /** OIDC token 端点。 */
    @Bean
    public OidcTokenController oidcTokenController(OidcTokenService tokenService) {
        return new OidcTokenController(tokenService);
    }

    /** OIDC userinfo 端点。 */
    @Bean
    public OidcUserInfoController oidcUserInfoController(OAuth2UserInfoService userInfoService) {
        return new OidcUserInfoController(userInfoService);
    }

    /** OIDC JWKS 端点。 */
    @Bean
    public OidcJwksController oidcJwksController(OidcSigningKeyManager keyManager) {
        return new OidcJwksController(keyManager);
    }

    /** OIDC Discovery 端点。 */
    @Bean
    public OidcDiscoveryController oidcDiscoveryController() {
        return new OidcDiscoveryController();
    }

    /** 读取整数型宿主参数；缺失或非法时回退默认值。 */
    private int intSetting(ApplicationPluginBootstrap bootstrap, String key, int defaultValue) {
        try {
            return Integer.parseInt(bootstrap.setting(key, String.valueOf(defaultValue)));
        } catch (NumberFormatException e) {
            log.warn("Invalid OIDC plugin setting; using default: key={}, exception={}",
                    key, e.getClass().getSimpleName());
            return defaultValue;
        }
    }
}
