package com.cu.identityhub.admin.security;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 管理端 Web 配置：注册功能判定拦截器（在界面分派层执行；登录会话仍由过滤器在更早阶段保证）。
 *
 * @author kewen
 * @since 2026-12-15
 */
@Configuration
public class AdminWebMvcConfig implements WebMvcConfigurer {

    /** 功能判定拦截器。 */
    private final AdminFunctionInterceptor adminFunctionInterceptor;

    /**
     * 构造管理端 Web 配置。
     *
     * @param adminFunctionInterceptor 功能判定拦截器
     */
    public AdminWebMvcConfig(AdminFunctionInterceptor adminFunctionInterceptor) {
        this.adminFunctionInterceptor = adminFunctionInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(adminFunctionInterceptor).addPathPatterns("/api/admin/**");
    }
}
