package com.cu.sso.plugin.notification.bridge;

import com.cu.sso.notification.core.NotificationPluginRegistry;
import com.cu.sso.notification.runtime.config.NotificationRuntimeAutoConfiguration;
import com.cu.sso.notification.runtime.service.NotificationInstanceResolver;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;

/**
 * 统一认证通知桥接自动装配：通知运行时提供 resolver/registry 时注册桥接 Bean。
 *
 * <p>桥接 Bean 同时实现邮箱和短信认证插件的发送端口；任一运行时 Bean 缺失时不注册，
 * 认证插件在 notification 模式下按配置错误 fail-closed，own 模式不受影响。</p>
 *
 * @author kewen
 * @since 2026-12-10
 */
@AutoConfiguration
@AutoConfigureAfter(NotificationRuntimeAutoConfiguration.class)
@ConditionalOnBean({NotificationInstanceResolver.class, NotificationPluginRegistry.class})
public class AuthenticationNotificationBridgeAutoConfiguration {

    /**
     * 创建统一认证通知桥接。
     *
     * @param resolver 通知源启用实例解析器
     * @param registry 通知插件注册表
     * @return 统一桥接
     */
    @Bean
    public AuthenticationNotificationBridge authenticationNotificationBridge(
            NotificationInstanceResolver resolver, NotificationPluginRegistry registry) {
        return new AuthenticationNotificationBridge(resolver, registry);
    }
}
