package com.cu.identityhub.portal.file;

import static org.assertj.core.api.Assertions.assertThat;

import com.cu.identityhub.plugin.application.core.ApplicationPlugin;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.core.model.ApplicationSessionView;
import com.cu.identityhub.plugin.application.core.model.CrossSiteRedirectDirective;
import com.cu.identityhub.plugin.application.core.model.ParsedAuthorizationRequest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 门户插件默认图适配测试：进程内缓存使重复读取不重复取资源，且交付字节与缓存隔离。
 *
 * @author kewen
 * @since 2026-12-16
 */
class PluginDefaultIconsTest {

    private static final String LOCATION = "META-INF/application-plugin/oauth2/default-icon.png";

    @Test
    void cachesDefaultIconBytesAndIsolatesCallerMutation() throws Exception {
        ApplicationPlugin plugin = oauth2PluginStub();

        var first = PluginDefaultIcons.readDefaultIcon(plugin, LOCATION).orElseThrow();
        byte[] expected = resourceBytes(LOCATION);
        assertThat(first.pluginDefaultBytes()).isEqualTo(expected);
        assertThat(first.metadata().sha256()).hasSize(64);
        assertThat(first.metadata().contentType()).isEqualTo("image/png");

        // 调用方改动首次交付的字节不得污染进程内缓存：第二次读取仍返回原始字节与同一摘要。
        first.pluginDefaultBytes()[0] = (byte) (first.pluginDefaultBytes()[0] ^ 0xFF);
        var second = PluginDefaultIcons.readDefaultIcon(plugin, LOCATION).orElseThrow();
        assertThat(second.pluginDefaultBytes()).isEqualTo(expected);
        assertThat(second.metadata().sha256()).isEqualTo(first.metadata().sha256());
        assertThat(second.pluginDefaultBytes()).isNotSameAs(first.pluginDefaultBytes());
    }

    @Test
    void missingResourceStaysEmptyAcrossCalls() {
        ApplicationPlugin plugin = oauth2PluginStub();

        assertThat(PluginDefaultIcons.readDefaultIcon(plugin, "META-INF/application-plugin/oauth2/no-such-icon.png"))
                .isEmpty();
        assertThat(PluginDefaultIcons.readDefaultIcon(plugin, "META-INF/application-plugin/oauth2/no-such-icon.png"))
                .isEmpty();
        assertThat(PluginDefaultIcons.readDefaultIcon(null, LOCATION)).isEmpty();
    }

    private byte[] resourceBytes(String location) throws Exception {
        try (var input = getClass().getResourceAsStream("/" + location)) {
            assertThat(input).as(location).isNotNull();
            return input.readAllBytes();
        }
    }

    /** OAuth2 插件替身：默认图位置指向真实 JAR 资源。 */
    private ApplicationPlugin oauth2PluginStub() {
        return new ApplicationPlugin() {
            @Override
            public String applicationPluginId() {
                return "oauth2";
            }

            @Override
            public String displayName() {
                return "OAuth2";
            }

            @Override
            public ParsedAuthorizationRequest parseAuthorizationRequest(
                    ApplicationPluginInstanceView application, Map<String, String> parameters) {
                return new ParsedAuthorizationRequest("/callback", "GET", List.of());
            }

            @Override
            public CrossSiteRedirectDirective finishAuthorization(ApplicationSessionView session) {
                return new CrossSiteRedirectDirective(null, null, List.of(), List.of());
            }

            @Override
            public String defaultIconLocation() {
                return LOCATION;
            }
        };
    }
}
