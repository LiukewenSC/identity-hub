package com.cu.identityhub.admin;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;

/**
 * 管理端装配入口：限定扫描管理端包，注册管理接口、会话过滤与配置。
 *
 * @author kewen
 * @since 2026-12-11
 */
@AutoConfiguration
@ComponentScan(value = "com.cu.identityhub.admin",
        excludeFilters = @ComponentScan.Filter(type = FilterType.REGEX, pattern = ".*TestController.*"))
public class AdminAutoConfiguration {
}
