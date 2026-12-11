package com.cu.identityhub.plugin.authentication.oidc;

import com.cu.identityhub.plugin.authentication.core.host.PluginBootstrap;
import com.cu.identityhub.plugin.authentication.core.host.ExternalIdentityResolver;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * OIDC 认证源插件的自动装配：宿主只需添加本模块依赖即可获得插件，
 * 不需要修改主模块源码、扫描范围或配置文件。
 * 缓存与宿主参数统一从契约模块的 PluginBootstrap 取，插件不引用任何宿主类型。
 *
 * @author kewen
 * @since 2026-12-06
 */
@AutoConfiguration
public class OidcPluginAutoConfiguration {

    /** 生成 state、nonce 与 PKCE 上下文。 */
    @Bean
    public OidcProtocolContextService oidcProtocolContextService() {
        return new OidcProtocolContextService();
    }

    /** Discovery 文档客户端，按 issuer 隔离缓存。 */
    @Bean
    public OidcDiscoveryClient oidcDiscoveryClient() {
        return new OidcDiscoveryClient();
    }

    /** JWKS 客户端，按 jwks_uri 隔离缓存。 */
    @Bean
    public OidcJwksClient oidcJwksClient(OidcDiscoveryClient discoveryClient) {
        return new OidcJwksClient(discoveryClient);
    }

    /** ID Token 签名与声明校验器。 */
    @Bean
    public OidcIdTokenValidator oidcIdTokenValidator(OidcJwksClient jwksClient) {
        return new OidcIdTokenValidator(jwksClient);
    }

    /** 授权码交换客户端。 */
    @Bean
    public OidcTokenClient oidcTokenClient(OidcDiscoveryClient discoveryClient) {
        return new OidcTokenClient(discoveryClient);
    }

    /** 授权 URL 构造器。 */
    @Bean
    public OidcAuthorizationUrlBuilder oidcAuthorizationUrlBuilder(OidcDiscoveryClient discoveryClient,
                                                                  OidcProtocolContextService contextService) {
        return new OidcAuthorizationUrlBuilder(discoveryClient, contextService);
    }

    /** 插件私有协议上下文 Store，使用宿主提供的 scoped cache。 */
    @Bean
    public OidcAuthContextStore oidcAuthContextStore(PluginBootstrap bootstrap) {
        return new CacheOidcAuthContextStore(
                bootstrap.cacheFor(OidcPlugin.SYSTEM_PLUGIN_OIDC, "v1"));
    }

    /** 装配 OIDC 插件并触发宿主初始化钩子。 */
    @Bean
    public OidcPlugin oidcPlugin(OidcAuthContextStore contextStore,
                                 OidcProtocolContextService protocolContextService,
                                 OidcAuthorizationUrlBuilder authorizationUrlBuilder,
                                 OidcTokenClient tokenClient,
                                 OidcIdTokenValidator idTokenValidator,
                                 ExternalIdentityResolver externalIdentityResolver,
                                 PluginBootstrap bootstrap) {
        OidcPlugin plugin = new OidcPlugin(contextStore, protocolContextService,
                authorizationUrlBuilder, tokenClient, idTokenValidator, externalIdentityResolver);
        plugin.initialize(bootstrap);
        return plugin;
    }
}
