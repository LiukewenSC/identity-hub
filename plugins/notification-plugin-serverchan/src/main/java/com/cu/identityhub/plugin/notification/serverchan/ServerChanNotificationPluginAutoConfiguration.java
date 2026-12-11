package com.cu.identityhub.plugin.notification.serverchan;

import com.cu.identityhub.plugin.notification.core.host.NotificationPluginBootstrap;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * ServerChan 通知插件的自动装配：宿主只需添加本模块依赖即可获得该渠道。
 *
 * @author kewen
 * @since 2026-12-09
 */
@AutoConfiguration
public class ServerChanNotificationPluginAutoConfiguration {

    /**
     * ServerChan 发送器。
     *
     * @return ServerChan 发送器
     */
    @Bean
    public ServerChanSender serverChanSender() {
        return new HttpServerChanSender();
    }

    /**
     * 创建 ServerChan 通知插件并执行宿主初始化回调。
     *
     * @param sender    ServerChan 发送器
     * @param bootstrap 宿主引导上下文
     * @return ServerChan 通知插件
     */
    @Bean
    public ServerChanNotificationPlugin serverChanNotificationPlugin(
            ServerChanSender sender, NotificationPluginBootstrap bootstrap) {
        ServerChanNotificationPlugin plugin = new ServerChanNotificationPlugin(sender);
        plugin.initialize(bootstrap);
        return plugin;
    }
}
