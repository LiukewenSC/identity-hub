package com.cu.identityhub.starter;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * identity-hub 唯一可运行入口：装配 SSO 核心、admin-web 与 portal-web。
 *
 * @author kewen
 * @since 2026-12-11
 */
@SpringBootApplication
public class IdentityHubStarterApp {

    /**
     * 启动 identity-hub 服务。
     *
     * @param args 启动参数
     */
    public static void main(String[] args) {
        SpringApplication.run(IdentityHubStarterApp.class, args);
    }
}
