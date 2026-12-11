package com.cu.identityhub.host.notification.internal.repository;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Configuration;

/**
 * 通知设置持久化装配：只扫描本功能的 Mapper，Repository 实现由组件扫描注册。
 * 通知源实例 Mapper 由 notification 运行时模块自行装配。
 *
 * @author kewen
 * @since 2026-12-09
 */
@Configuration(proxyBeanMethods = false)
@MapperScan("com.cu.identityhub.host.notification.internal.repository.mybatis.mapper")
public class NotificationPersistenceConfiguration {
}
