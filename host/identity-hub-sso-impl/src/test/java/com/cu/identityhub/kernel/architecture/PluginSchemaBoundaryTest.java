package com.cu.identityhub.kernel.architecture;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 校验插件模块不包含数据库 DDL：所有表结构必须由宿主中央 schema 拥有。
 *
 * @author kewen
 * @since 2026-12-09
 */
class PluginSchemaBoundaryTest {

    private static final List<String> PLUGIN_SOURCE_ROOTS = List.of(
            "plugins/application-plugin-saml/src/main/java",
            "plugins/authentication-plugin-oidc/src/main/java",
            "plugins/authentication-plugin-password/src/main/java",
            "plugins/authentication-plugin-saml/src/main/java",
            "plugins/authentication-plugin-email-code/src/main/java",
            "plugins/authentication-plugin-sms-code/src/main/java",
            "plugins/notification-plugin-email/src/main/java",
            "plugins/notification-plugin-sms/src/main/java");

    @Test
    void pluginSourcesContainNoDdl() throws IOException {
        for (String root : PLUGIN_SOURCE_ROOTS) {
            Path directory = Path.of(root);
            assertThat(directory).as("plugin source root %s", root).isDirectory();
            try (Stream<Path> files = Files.walk(directory)) {
                for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                    String source = Files.readString(file, StandardCharsets.UTF_8).toUpperCase();
                    assertThat(source)
                            .as("%s must not contain DDL", file)
                            .doesNotContain("CREATE TABLE")
                            .doesNotContain("ALTER TABLE")
                            .doesNotContain("DROP TABLE");
                }
            }
        }
    }
}
