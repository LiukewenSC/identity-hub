package com.cu.identityhub.plugin.authentication.saml;

import com.cu.identityhub.plugin.authentication.core.host.ExternalIdentityResolver;
import com.cu.identityhub.plugin.authentication.core.host.PluginBootstrap;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * SAML 认证源插件自动装配：宿主只增加本模块依赖即可获得插件。
 * 插件不引用宿主类型，缓存与运行时参数统一来自 PluginBootstrap。
 *
 * @author kewen
 * @since 2026-12-07
 */
@AutoConfiguration
public class SamlPluginAutoConfiguration {

    @Bean
    public SamlProtocolContextService samlProtocolContextService() {
        return new SamlProtocolContextService();
    }

    @Bean
    public SamlAuthnRequestBuilder samlAuthnRequestBuilder() {
        return new SamlAuthnRequestBuilder();
    }

    @Bean
    public SamlResponseParser samlResponseParser() {
        return new SamlResponseParser();
    }

    @Bean
    public SamlSignatureValidator samlSignatureValidator() {
        return new SamlSignatureValidator();
    }

    @Bean
    public SamlResponseValidator samlResponseValidator() {
        return new SamlResponseValidator();
    }

    @Bean
    public SamlIdentityExtractor samlIdentityExtractor() {
        return new SamlIdentityExtractor();
    }

    @Bean
    public SamlAuthContextStore samlAuthContextStore(PluginBootstrap bootstrap) {
        return new CacheSamlAuthContextStore(
                bootstrap.cacheFor(SamlPlugin.SYSTEM_PLUGIN_SAML, "v1"));
    }

    /** 组装 SAML 插件，并把宿主共享上下文注入插件实例。 */
    @Bean
    public SamlPlugin samlPlugin(SamlAuthContextStore contextStore,
                                 SamlProtocolContextService contextService,
                                 SamlAuthnRequestBuilder requestBuilder,
                                 SamlResponseParser responseParser,
                                 SamlSignatureValidator signatureValidator,
                                 SamlResponseValidator responseValidator,
                                 SamlIdentityExtractor identityExtractor,
                                 ExternalIdentityResolver externalIdentityResolver,
                                 PluginBootstrap bootstrap) {
        SamlPlugin plugin = new SamlPlugin(contextStore, contextService, requestBuilder,
                responseParser, signatureValidator, responseValidator, identityExtractor,
                externalIdentityResolver);
        plugin.initialize(bootstrap);
        return plugin;
    }
}
