package com.cu.sso.server.application.repository;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Configuration;

/**
 * 应用实例持久化装配：只扫描本功能的 Mapper，Repository 实现由组件扫描注册。
 *
 * @author kewen
 * @since 2026-12-09
 */
@Configuration(proxyBeanMethods = false)
@MapperScan("com.cu.sso.server.application.repository.mybatis.mapper")
public class ApplicationPersistenceConfiguration {
}
