package com.cu.sso.server;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 登录插件 Demo 的 Spring Boot 启动入口；启动时自动装配 Web 层、
 * 静态登录页与 SSO 回调页，以及基于 SQLite 的数据初始化。
 * @author kewen
 * @since 2026-09-25
 */
@SpringBootApplication
@MapperScan("com.cu.sso.server.repository.mybatis.mapper")
public class IdentityHubServerApp {

    /**
     * 启动 identity-hub SSO 服务。
     *
     * @param args 启动参数
     */
    public static void main(String[] args) {

        SpringApplication.run(IdentityHubServerApp.class, args);
    }
}
