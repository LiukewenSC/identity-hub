package com.cu.sso.application.oidc;

import com.cu.sso.application.core.host.ApplicationPluginBootstrap;
import com.cu.sso.application.core.host.ApplicationPluginStateStore;
import com.cu.sso.application.core.host.ApplicationUserDirectory;
import com.cu.sso.application.oauth2.support.OAuth2ApplicationConfigParser;
import com.cu.sso.application.oauth2.support.OAuth2ProtocolSupport;
import com.cu.sso.application.oauth2.support.OAuth2TokenEndpointService;
import com.cu.sso.application.oauth2.support.OAuth2UserInfoService;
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

    /** OIDC 应用配置解析器。 */
    @Bean
    public OidcApplicationConfigParser oidcApplicationConfigParser(OAuth2ApplicationConfigParser oauth2ConfigParser) {
        return new OidcApplicationConfigParser(oauth2ConfigParser);
    }

    /** OIDC 授权请求解析器。 */
    @Bean
    public OidcAuthorizationRequestParser oidcAuthorizationRequestParser(OidcApplicationConfigParser configParser) {
        return new OidcAuthorizationRequestParser(configParser);
    }

    /** RSA 签名密钥；构造时从宿主状态存储加载或生成。 */
    @Bean
    public OidcKeyService oidcKeyService(ApplicationPluginStateStore stateStore) {
        return new OidcKeyService(stateStore);
    }

    /** OIDC token 服务。 */
    @Bean
    public OidcTokenService oidcTokenService(OAuth2TokenEndpointService tokenEndpointService,
                                             OAuth2ProtocolSupport protocolSupport,
                                             OidcKeyService keyService,
                                             ApplicationUserDirectory applicationUserDirectory,
                                             ObjectMapper objectMapper,
                                             ApplicationPluginBootstrap bootstrap) {
        return new OidcTokenService(
                tokenEndpointService,
                protocolSupport,
                keyService,
                applicationUserDirectory,
                objectMapper,
                intSetting(bootstrap, "id-token-ttl-seconds", 300));
    }

    /** OIDC 应用插件 SPI 实现。 */
    @Bean
    public OidcApplicationPlugin oidcApplicationPlugin(OAuth2ProtocolSupport protocolSupport,
                                                       OidcAuthorizationRequestParser authorizationRequestParser,
                                                       OidcApplicationConfigParser configParser,
                                                       ObjectMapper objectMapper,
                                                       ApplicationPluginBootstrap bootstrap) {
        OidcApplicationPlugin plugin = new OidcApplicationPlugin(
                protocolSupport, authorizationRequestParser, configParser, objectMapper);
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
    public OidcJwksController oidcJwksController(OidcKeyService keyService) {
        return new OidcJwksController(keyService);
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
            return defaultValue;
        }
    }
}
