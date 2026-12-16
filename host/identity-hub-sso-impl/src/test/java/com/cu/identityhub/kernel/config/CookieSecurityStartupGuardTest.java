package com.cu.identityhub.kernel.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/**
 * 验证 prod profile 下会话 Cookie 未启用 Secure 时启动失败的守卫口径。
 *
 * @author kewen
 * @since 2026-12-16
 */
class CookieSecurityStartupGuardTest {

    @Test
    void prodWithoutSecureFailsStartup() {
        AppProperties properties = new AppProperties();
        properties.setCookieSecure(false);
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("prod");

        assertThatThrownBy(() -> new CookieSecurityStartupGuard(properties, environment))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("cookie-secure");
    }

    @Test
    void prodWithSecureStarts() {
        AppProperties properties = new AppProperties();
        properties.setCookieSecure(true);
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("prod");

        assertThatCode(() -> new CookieSecurityStartupGuard(properties, environment))
                .doesNotThrowAnyException();
    }

    @Test
    void nonProdWithoutSecureStarts() {
        AppProperties properties = new AppProperties();
        properties.setCookieSecure(false);

        assertThatCode(() -> new CookieSecurityStartupGuard(properties, new MockEnvironment()))
                .doesNotThrowAnyException();
    }

    @Test
    void sameSiteNoneWithoutSecureFailsInAnyProfile() {
        AppProperties properties = new AppProperties();
        properties.setCookieSecure(false);
        properties.setCookieSameSite("None");

        assertThatThrownBy(() -> new CookieSecurityStartupGuard(properties, new MockEnvironment()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("SameSite=None");
    }
}
