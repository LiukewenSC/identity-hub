package com.cu.identityhub.host.audit.internal.web;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 审计 Web MVC 装配：把管理操作审计拦截器加入控制器分派链。
 *
 * @author kewen
 * @since 2026-12-15
 */
@Configuration(proxyBeanMethods = false)
public class AuditWebMvcConfiguration implements WebMvcConfigurer {

    /** 管理操作审计拦截器。 */
    private final AuditWebInterceptor interceptor;

    /**
     * 创建审计 MVC 配置。
     *
     * @param interceptor 管理操作审计拦截器
     */
    public AuditWebMvcConfiguration(AuditWebInterceptor interceptor) {
        this.interceptor = interceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(interceptor);
    }
}
