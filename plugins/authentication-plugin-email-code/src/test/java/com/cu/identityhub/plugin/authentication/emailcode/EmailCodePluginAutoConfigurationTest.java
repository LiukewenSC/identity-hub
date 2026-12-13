package com.cu.identityhub.plugin.authentication.emailcode;

import com.cu.identityhub.core.cache.MapCacheFactory;
import com.cu.identityhub.plugin.authentication.core.host.PluginBootstrap;
import com.cu.identityhub.plugin.authentication.core.host.AuthenticationFailureRecorder;
import com.cu.identityhub.plugin.authentication.core.host.LocalAccountLookup;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * 验证自动装配能创建邮箱插件并使用 scoped cache 挑战 Store。
 *
 * @author kewen
 * @since 2026-12-07
 */
class EmailCodePluginAutoConfigurationTest {

    @Test
    void createsPluginWithScopedCacheStore() {
        PluginBootstrap bootstrap = new PluginBootstrap(null, 3600, Map.of(), new MapCacheFactory());

        ApplicationContextRunner contextRunner = new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(EmailCodePluginAutoConfiguration.class))
                .withBean(LocalAccountLookup.class, () -> mock(LocalAccountLookup.class))
                .withBean(AuthenticationFailureRecorder.class, () -> mock(AuthenticationFailureRecorder.class))
                .withBean(PluginBootstrap.class, () -> bootstrap);

        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(EmailCodePlugin.class);
            assertThat(context).hasSingleBean(EmailCodeChallengeStore.class);
            EmailCodePlugin plugin = context.getBean(EmailCodePlugin.class);
            assertThat(plugin.authenticationPluginId()).isEqualTo(EmailCodePlugin.SYSTEM_PLUGIN_EMAIL_CODE);
            assertThat(plugin.displayName()).isEqualTo("Email Login");
        });
    }
}
