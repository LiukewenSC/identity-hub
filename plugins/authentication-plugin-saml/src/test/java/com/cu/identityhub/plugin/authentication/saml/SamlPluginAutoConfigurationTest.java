package com.cu.identityhub.plugin.authentication.saml;

import com.cu.identityhub.core.cache.MapCacheFactory;
import com.cu.identityhub.plugin.authentication.core.host.ExternalIdentityResolver;
import com.cu.identityhub.plugin.authentication.core.host.PluginBootstrap;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 SAML 插件自动装配与 scoped cache 上下文 Store。
 *
 * @author kewen
 * @since 2026-12-07
 */
class SamlPluginAutoConfigurationTest {

    @Test
    void registersSamlPluginWithHostCallbacks() {
        PluginBootstrap bootstrap = new PluginBootstrap(null, 3600, Map.of(), new MapCacheFactory());

        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(SamlPluginAutoConfiguration.class))
                .withBean(PluginBootstrap.class, () -> bootstrap)
                .withBean(ExternalIdentityResolver.class,
                        () -> (instanceView, subject) -> Optional.empty())
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(SamlPlugin.class);
                    assertThat(context.getBean(SamlPlugin.class).authenticationPluginId())
                            .isEqualTo(SamlPlugin.SYSTEM_PLUGIN_SAML);
                    assertThat(context.getBean(SamlPlugin.class).callbackCookieName())
                            .isEqualTo("saml_relay_state");
                });
    }
}
