package com.cu.sso.server.config;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

/**
 * 验证全局登录配置绑定。
 *
 * @author kewen
 * @since 2026-12-05
 */
class AppPropertiesTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(TestConfiguration.class)
            .withPropertyValues(
                    "login-demo.frontend-base-url=http://localhost:9001/frontend/login/",
                    "login-demo.oidc-client-secret=from-environment",
                    "login-demo.admin-token=test-admin-token");

    @Test
    void bindsGlobalConfiguration() {
        contextRunner.run(context -> {
            Assertions.assertThat(context).hasNotFailed();
            AppProperties properties = context.getBean(AppProperties.class);
            Assertions.assertThat(properties.getFrontendBaseUrl())
                    .isEqualTo("http://localhost:9001/frontend/login/");
            Assertions.assertThat(properties.getOidcClientSecretFile())
                    .isEqualTo("data/oidc-client-secret.txt");
            Assertions.assertThat(properties.getOidcClientSecret()).isEqualTo("from-environment");
            Assertions.assertThat(properties.getAdminToken()).isEqualTo("test-admin-token");
            Assertions.assertThat(properties.getTraceTtlSeconds()).isEqualTo(3600);
        });
    }

    @Test
    void usesDefaultFrontendBaseUrl() {
        new ApplicationContextRunner()
                .withUserConfiguration(TestConfiguration.class)
                .run(context -> {
                    Assertions.assertThat(context).hasNotFailed();
                    Assertions.assertThat(context.getBean(AppProperties.class).getFrontendBaseUrl())
                            .isEqualTo("http://localhost:9001/frontend/login/");
                });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(AppProperties.class)
    static class TestConfiguration {
    }
}
