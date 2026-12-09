package com.cu.sso.server.application.config;

import com.cu.sso.application.core.ApplicationPlugin;
import com.cu.sso.application.core.ApplicationPluginRegistry;
import com.cu.sso.application.core.DefaultApplicationPluginRegistry;
import com.cu.sso.application.core.host.ApplicationPluginBootstrap;
import com.cu.sso.core.cache.CacheFactory;
import com.cu.sso.server.config.AppProperties;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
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
     * 只有持久密钥等数据才使用同一个 DataSource。
     */
    @Bean
    public ApplicationPluginBootstrap applicationPluginBootstrap(DataSource dataSource, AppProperties appProperties,
                                                                 CacheFactory cacheFactory) {
        return new ApplicationPluginBootstrap(dataSource, Map.of(
                "authorization-code-ttl-seconds", String.valueOf(appProperties.getOauthCodeTtlSeconds()),
                "access-token-ttl-seconds", String.valueOf(appProperties.getAccessTokenTtlSeconds())), cacheFactory);
    }
}
