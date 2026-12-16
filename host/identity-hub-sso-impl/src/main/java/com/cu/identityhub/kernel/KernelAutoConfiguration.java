package com.cu.identityhub.kernel;

import com.cu.identityhub.kernel.config.AppProperties;
import com.cu.identityhub.kernel.web.security.SessionCookieSettings;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;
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

    /**
     * 向容器提供三处会话 Cookie 共用的安全设置：类型在 sso-api，两端 Web 模块
     * 只依赖契约模块即可注入，配置值来自宿主 AppProperties。
     *
     * @param appProperties 应用配置
     * @return Cookie 安全设置
     */
    @Bean
    public SessionCookieSettings sessionCookieSettings(AppProperties appProperties) {
        return appProperties.sessionCookieSettings();
    }
}
