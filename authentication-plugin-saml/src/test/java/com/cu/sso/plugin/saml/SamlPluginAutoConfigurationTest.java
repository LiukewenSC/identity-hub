package com.cu.sso.plugin.saml;

import com.cu.sso.plugin.core.host.ExternalIdentityResolver;
import com.cu.sso.plugin.core.host.PluginBootstrap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class SamlPluginAutoConfigurationTest {

    @TempDir
    Path tempDir;

    @Test
    void registersSamlPluginWithHostCallbacks() throws Exception {
        Path database = Files.createTempFile(tempDir, "saml-auto-config", ".db");
        DriverManagerDataSource dataSource = new DriverManagerDataSource("jdbc:sqlite:" + database.toAbsolutePath());
        JdbcClient.create(dataSource).sql("CREATE TABLE auth_trace (trace_id TEXT PRIMARY KEY)").update();
        PluginBootstrap bootstrap = new PluginBootstrap(dataSource, 3600, Map.of());

        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(SamlPluginAutoConfiguration.class))
                .withBean(PluginBootstrap.class, () -> bootstrap)
                .withBean(ExternalIdentityResolver.class,
                        () -> (instanceView, subject) -> Optional.empty())
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(SamlPlugin.class);
                    assertThat(context.getBean(SamlPlugin.class).authenticationPluginId())
                            .isEqualTo("system_plugin_saml");
                    assertThat(context.getBean(SamlPlugin.class).callbackCookieName())
                            .isEqualTo("saml_relay_state");
                });
    }
}
