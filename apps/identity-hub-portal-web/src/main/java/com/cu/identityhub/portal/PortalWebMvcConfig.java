package com.cu.identityhub.portal;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 门户静态入口转发：嵌套 jar 中门户目录的欢迎页解析不可靠（目录请求 404），
 * 显式把门户入口转发到已验证可达的 index.html，子资源仍由默认静态资源处理服务。
 *
 * @author kewen
 * @since 2026-12-11
 */
@Configuration
public class PortalWebMvcConfig implements WebMvcConfigurer {

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addViewController("/frontend/portal")
                .setViewName("forward:/frontend/portal/index.html");
        registry.addViewController("/frontend/portal/")
                .setViewName("forward:/frontend/portal/index.html");
    }
}
