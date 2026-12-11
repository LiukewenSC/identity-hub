package com.cu.identityhub.kernel.application.config;

import com.cu.identityhub.plugin.application.core.ApplicationPlugin;
import com.cu.identityhub.plugin.application.core.ApplicationPluginRegistry;
import com.cu.identityhub.plugin.application.core.DefaultApplicationPluginRegistry;
import com.cu.identityhub.plugin.application.core.host.ApplicationPluginBootstrap;
import com.cu.identityhub.plugin.application.core.host.ApplicationPluginStateService;
import com.cu.identityhub.core.cache.CacheFactory;
import com.cu.identityhub.kernel.config.AppProperties;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 应用插件注册表与运行时上下文装配：宿主只收集容器内的
 * ApplicationPlugin Bean，不维护具体插件白名单。
 *
 * @author kewen
 * @since 2026-12-07
 */
@Configuration
public class ApplicationPluginRegistryConfig {

    /** Spring 注入全部 ApplicationPlugin Bean，按 applicationPluginId 建立索引。 */
    @Bean
    public ApplicationPluginRegistry applicationPluginRegistry(List<ApplicationPlugin> plugins) {
        return new DefaultApplicationPluginRegistry(plugins);
    }

    /**
     * 交付给应用插件的运行时上下文。短期协议状态通过 scoped cache 读写，
     * 持久状态通过宿主提供的 state service 读写，插件不再获得数据库入口。
     */
    @Bean
    public ApplicationPluginBootstrap applicationPluginBootstrap(AppProperties appProperties,
                                                                 CacheFactory cacheFactory,
                                                                 ApplicationPluginStateService stateService) {
        return new ApplicationPluginBootstrap(Map.of(
                "authorization-code-ttl-seconds", String.valueOf(appProperties.getOauthCodeTtlSeconds()),
                "access-token-ttl-seconds", String.valueOf(appProperties.getAccessTokenTtlSeconds())),
                cacheFactory, stateService);
    }
}
