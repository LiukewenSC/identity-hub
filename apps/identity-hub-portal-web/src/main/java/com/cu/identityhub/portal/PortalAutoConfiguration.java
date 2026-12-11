package com.cu.identityhub.portal;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.ComponentScan;

/**
 * 用户端装配入口：限定扫描用户端包，注册门户接口与会话过滤。
 *
 * @author kewen
 * @since 2026-12-11
 */
@AutoConfiguration
@ComponentScan("com.cu.identityhub.portal")
public class PortalAutoConfiguration {
}
