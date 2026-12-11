package com.cu.identityhub.kernel.authentication.config;

import com.cu.identityhub.kernel.config.AppProperties;

import com.cu.identityhub.plugin.authentication.core.AuthenticationPlugin;
import com.cu.identityhub.plugin.authentication.core.DefaultPluginRegistry;
import com.cu.identityhub.plugin.authentication.core.PluginRegistry;
import com.cu.identityhub.core.cache.CacheFactory;
import com.cu.identityhub.plugin.authentication.core.host.PluginBootstrap;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 认证插件注册表装配：注册表实现已下沉到契约模块，宿主只负责把容器内的
 * AuthenticationPlugin Bean 收集起来交给它。
 *
 * @author kewen
 * @since 2026-12-06
 */
@Configuration
public class PluginRegistryConfig {

    /** Spring 注入全部 AuthenticationPlugin Bean，按 authenticationPluginId 建立索引。 */
    @Bean
    public PluginRegistry pluginRegistry(List<AuthenticationPlugin> plugins) {
        return new DefaultPluginRegistry(plugins);
    }

    /**
     * 交付给插件的运行时上下文。短期流程状态通过 scoped cache 读写，
     * 只有持久密钥等数据才使用同一个 DataSource。
     */
    @Bean
    public PluginBootstrap pluginBootstrap(DataSource dataSource, AppProperties appProperties,
                                           CacheFactory cacheFactory) {
        return new PluginBootstrap(dataSource, appProperties.getTraceTtlSeconds(), Map.of(), cacheFactory);
    }
}
