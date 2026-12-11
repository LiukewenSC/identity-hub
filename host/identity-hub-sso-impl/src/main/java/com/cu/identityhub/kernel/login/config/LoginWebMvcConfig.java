package com.cu.identityhub.kernel.login.config;

import com.cu.identityhub.kernel.login.web.LoginStateResolver;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

/**
 * 登录 Web MVC 配置：只注册登录态参数解析器，
 * 静态资源与页面路由由通用 {@code web.config.WebMvcConfig} 负责。
 *
 * @author kewen
 * @since 2026-12-09
 */
@Configuration
public class LoginWebMvcConfig implements WebMvcConfigurer {

    /** 登录态参数解析器。 */
    private final LoginStateResolver loginStateResolver;

    public LoginWebMvcConfig(LoginStateResolver loginStateResolver) {
        this.loginStateResolver = loginStateResolver;
    }

    /** 注册 {@code @LoginStateParam} 参数解析器。 */
    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(loginStateResolver);
    }
}
