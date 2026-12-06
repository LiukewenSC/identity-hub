package com.cu.sso.server.config;

import com.cu.sso.plugin.core.AuthenticationPlugin;
import com.cu.sso.plugin.core.DefaultPluginRegistry;
import com.cu.sso.plugin.core.PluginRegistry;
import com.cu.sso.plugin.core.host.PluginBootstrap;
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
     * 交付给插件的运行时上下文。
     * 插件用同一个 DataSource 访问自己的私有表，因此其写入被宿主事务覆盖。
     */
    @Bean
    public PluginBootstrap pluginBootstrap(DataSource dataSource, AppProperties appProperties) {
        return new PluginBootstrap(dataSource, appProperties.getTraceTtlSeconds(), Map.of());
    }
}
