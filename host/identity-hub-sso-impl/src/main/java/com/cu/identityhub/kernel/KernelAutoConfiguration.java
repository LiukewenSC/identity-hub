package com.cu.identityhub.kernel;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.ComponentScan;

/**
 * SSO 内核装配入口：限定扫描本模块包，注册 login 编排、认证编排、web 基础设施与配置。
 *
 * @author kewen
 * @since 2026-12-11
 */
@AutoConfiguration
@ComponentScan("com.cu.identityhub.kernel")
public class KernelAutoConfiguration {
}
