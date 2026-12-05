package com.example.logindemo.config;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.SystemEnvironmentPropertySource;

import java.util.Map;

/**
 * 验证 OIDC 配置绑定与环境变量覆盖。
 *
 * @author kewen
 * @since 2026-12-05
 */
class AppPropertiesTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(TestConfiguration.class)
            .withPropertyValues(
                    "login-demo.oidc.issuer=http://localhost:9010",
                    "login-demo.oidc.client-id=login-plugins-demo",
                    "login-demo.oidc.client-secret=local-secret",
                    "login-demo.oidc.redirect-uri=http://localhost:9001/api/bff/v2.0/public/authenticate/oidc/callback"
            );

    @Test
    void bindsOidcConfiguration() {
        contextRunner.run(context -> {
            Assertions.assertThat(context).hasNotFailed();
            AppProperties.Oidc oidc = context.getBean(AppProperties.class).getOidc();
            Assertions.assertThat(oidc.getEnterpriseAuthId()).isEqualTo("oidc");
            Assertions.assertThat(oidc.getAuthId()).isEqualTo("system_plugin_oidc");
            Assertions.assertThat(oidc.getIssuer()).isEqualTo("http://localhost:9010");
            Assertions.assertThat(oidc.getClientId()).isEqualTo("login-plugins-demo");
            Assertions.assertThat(oidc.getClientSecret()).isEqualTo("local-secret");
            Assertions.assertThat(oidc.getRedirectUri())
                    .isEqualTo("http://localhost:9001/api/bff/v2.0/public/authenticate/oidc/callback");
            Assertions.assertThat(oidc.getScopes()).containsExactly("openid", "profile", "email");
        });
    }

    @Test
    void environmentVariableOverridesClientSecret() {
        contextRunner
                .withInitializer(context -> context.getEnvironment().getPropertySources().addFirst(
                        new SystemEnvironmentPropertySource("test-env",
                                Map.of("LOGIN_DEMO_OIDC_CLIENT_SECRET", "env-secret"))))
                .run(context -> {
                    Assertions.assertThat(context).hasNotFailed();
                    Assertions.assertThat(context.getBean(AppProperties.class).getOidc().getClientSecret())
                            .isEqualTo("env-secret");
                });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(AppProperties.class)
    static class TestConfiguration {
    }
}
