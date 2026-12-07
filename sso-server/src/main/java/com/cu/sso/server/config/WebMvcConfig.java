package com.cu.sso.server.config;

import com.cu.sso.server.resolver.LoginStateResolver;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

/**
 * Web MVC 配置：注册登录态参数解析器、前端与 SP 静态资源映射，
 * 以及登录页与 SP 回调页的转发路由。
 *
 * @author kewen
 * @since 2026-09-25
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    /** 登录态参数解析器。 */
    private final LoginStateResolver loginStateResolver;

    public WebMvcConfig(LoginStateResolver loginStateResolver) {
        this.loginStateResolver = loginStateResolver;
    }

    /** 注册 {@code @LoginStateParam} 参数解析器。 */
    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(loginStateResolver);
    }

    /** 把 /frontend/** 与 /sp/** 映射到 classpath 下的静态资源目录。 */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/frontend/**")
                .addResourceLocations("classpath:/static/frontend/");
        registry.addResourceHandler("/sp/**")
                .addResourceLocations("classpath:/static/sp/");
    }

    /** 登录页、管理页与 SP 回调页的转发路由。 */
    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addViewController("/frontend/login").setViewName("forward:/frontend/login/index.html");
        registry.addViewController("/frontend/login/").setViewName("forward:/frontend/login/index.html");
        // 管理页是独立 Vite 入口，目录访问转发到构建产物 index.html。
        registry.addViewController("/frontend/admin").setViewName("forward:/frontend/admin/index.html");
        registry.addViewController("/frontend/admin/").setViewName("forward:/frontend/admin/index.html");
        registry.addViewController("/sp/callback").setViewName("forward:/sp/callback.html");
        registry.addViewController("/sp-b/callback").setViewName("forward:/sp/callback.html");
    }
}
