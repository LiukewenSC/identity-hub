package com.cu.identityhub.plugin.application.oauth2;

import com.cu.identityhub.plugin.application.core.host.ApplicationPluginBootstrap;
import com.cu.identityhub.plugin.application.core.host.ApplicationRegistry;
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
 * OAuth2 应用插件自动装配：宿主只需添加本模块依赖即可获得授权码、
 * token 与 userinfo 端点，不需要修改主模块源码或扫描范围。
 *
 * @author kewen
 * @since 2026-12-07
 */
@AutoConfiguration
public class OAuth2PluginAutoConfiguration {

    /** 启动配置回退诊断日志；只记录配置键与异常类型。 */
    private static final Logger log = LoggerFactory.getLogger(OAuth2PluginAutoConfiguration.class);

    /** 解析应用私有 attributes。 */
    @Bean
    public OAuth2ApplicationConfigParser oauth2ApplicationConfigParser(ObjectMapper objectMapper) {
        return new OAuth2ApplicationConfigParser(objectMapper);
    }

    /** 授权码与 access token 私有状态；短期协议状态只写入 scoped cache。 */
    @Bean
    public OAuth2ProtocolSupport oauth2ProtocolSupport(ApplicationPluginBootstrap bootstrap) {
        return new OAuth2ProtocolSupport(
                bootstrap.cacheFor("app_plugin_oauth2", "v1"),
                intSetting(bootstrap, "authorization-code-ttl-seconds", 300),
                intSetting(bootstrap, "access-token-ttl-seconds", 3600));
    }

    /** token 端点共享服务。 */
    @Bean
    public OAuth2TokenEndpointService oauth2TokenEndpointService(OAuth2ProtocolSupport protocolSupport,
                                                                 ApplicationRegistry applicationRegistry,
                                                                 OAuth2ApplicationConfigParser configParser,
                                                                 ObjectMapper objectMapper) {
        return new OAuth2TokenEndpointService(protocolSupport, applicationRegistry, configParser, objectMapper);
    }

    /** userinfo 共享服务。 */
    @Bean
    public OAuth2UserInfoService oauth2UserInfoService(OAuth2ProtocolSupport protocolSupport,
                                                       ApplicationUserDirectory applicationUserDirectory) {
        return new OAuth2UserInfoService(protocolSupport, applicationUserDirectory);
    }

    /** OAuth2 应用插件 SPI 实现。 */
    @Bean
    public OAuth2ApplicationPlugin oauth2ApplicationPlugin(OAuth2ProtocolSupport protocolSupport,
                                                          OAuth2ApplicationConfigParser configParser,
                                                          ObjectMapper objectMapper,
                                                          ApplicationPluginBootstrap bootstrap) {
        OAuth2ApplicationPlugin plugin = new OAuth2ApplicationPlugin(protocolSupport, configParser, objectMapper);
        plugin.initialize(bootstrap);
        return plugin;
    }

    /** 兼容与新路径共用的 token 控制器。 */
    @Bean
    public OAuth2TokenController oauth2TokenController(OAuth2TokenEndpointService tokenEndpointService,
                                                       OAuth2ProtocolSupport protocolSupport) {
        return new OAuth2TokenController(tokenEndpointService, protocolSupport);
    }

    /** 兼容与新路径共用的 userinfo 控制器。 */
    @Bean
    public OAuth2UserInfoController oauth2UserInfoController(OAuth2UserInfoService userInfoService) {
        return new OAuth2UserInfoController(userInfoService);
    }

    /** 旧 /oauth/authorize 兼容跳转。 */
    @Bean
    public OAuth2AuthorizationAliasController oauth2AuthorizationAliasController() {
        return new OAuth2AuthorizationAliasController();
    }

    /** 读取整数型宿主参数；缺失或非法时回退默认值。 */
    private int intSetting(ApplicationPluginBootstrap bootstrap, String key, int defaultValue) {
        try {
            return Integer.parseInt(bootstrap.setting(key, String.valueOf(defaultValue)));
        } catch (NumberFormatException e) {
            log.warn("Invalid OAuth2 plugin setting; using default: key={}, exception={}",
                    key, e.getClass().getSimpleName());
            return defaultValue;
        }
    }
}
