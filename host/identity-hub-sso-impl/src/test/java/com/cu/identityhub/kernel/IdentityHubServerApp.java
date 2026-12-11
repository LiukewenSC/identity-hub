package com.cu.identityhub.kernel;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 测试用启动类：与已删除的主启动类同名，仅存在于测试源码， @SpringBootTest 据此发现上下文配置。
 *
 * @author kewen
 * @since 2026-12-11
 */
@SpringBootApplication
public class IdentityHubServerApp {

    /**
     * 测试入口启动方法（不由测试直接调用，仅满足启动类形态）。
     *
     * @param args 启动参数
     */
    public static void main(String[] args) {
        SpringApplication.run(IdentityHubServerApp.class, args);
    }
}
