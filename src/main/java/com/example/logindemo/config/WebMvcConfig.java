package com.example.logindemo.config;

import com.example.logindemo.resolver.LoginStateResolver;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final LoginStateResolver loginStateResolver;

    public WebMvcConfig(LoginStateResolver loginStateResolver) {
        this.loginStateResolver = loginStateResolver;
    }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(loginStateResolver);
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/frontend/**")
                .addResourceLocations("classpath:/static/frontend/");
        registry.addResourceHandler("/sp/**")
                .addResourceLocations("classpath:/static/sp/");
    }

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addViewController("/frontend/login").setViewName("forward:/frontend/login/index.html");
        registry.addViewController("/frontend/login/").setViewName("forward:/frontend/login/index.html");
        registry.addViewController("/sp/callback").setViewName("forward:/sp/callback.html");
        registry.addViewController("/sp-b/callback").setViewName("forward:/sp/callback.html");
    }
}
