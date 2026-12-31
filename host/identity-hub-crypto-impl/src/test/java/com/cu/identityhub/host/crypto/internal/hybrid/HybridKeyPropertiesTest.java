package com.cu.identityhub.host.crypto.internal.hybrid;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.mock.env.MockEnvironment;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证混合加密配置属性的绑定前缀、内容算法缺省值与 null/空白归一化。
 *
 * @author kewen
 * @since 2026-12-31
 */
class HybridKeyPropertiesTest {

    @Test
    void defaultsToAes256GcmWhenNoKeyConfigurationExists() {
        HybridKeyProperties properties = new HybridKeyProperties();

        assertThat(properties.contentAlgorithm("rsa-key"))
                .isEqualTo(HybridKeyProperties.DEFAULT_CONTENT_ALGORITHM);
        assertThat(properties.contentAlgorithm(null))
                .isEqualTo(HybridKeyProperties.DEFAULT_CONTENT_ALGORITHM);
        assertThat(properties.getKeys()).isEmpty();
    }

    @Test
    void bindsContentAlgorithmUnderHybridKeysPrefix() {
        MockEnvironment environment = new MockEnvironment();
        environment.setProperty("identity-hub.crypto.hybrid.keys.partner.content-algorithm", "SM4_GCM");
        environment.setProperty("identity-hub.crypto.hybrid.keys.other.content-algorithm", "AES_128_GCM");

        HybridKeyProperties properties = Binder.get(environment)
                .bind("identity-hub.crypto.hybrid", Bindable.of(HybridKeyProperties.class))
                .get();

        assertThat(properties.contentAlgorithm("partner")).isEqualTo("SM4_GCM");
        assertThat(properties.contentAlgorithm("other")).isEqualTo("AES_128_GCM");
        assertThat(properties.contentAlgorithm("unconfigured"))
                .isEqualTo(HybridKeyProperties.DEFAULT_CONTENT_ALGORITHM);
        assertThat(properties.getKeys()).containsOnlyKeys("partner", "other");
    }

    @Test
    void normalizesNullOrBlankContentAlgorithmToDefault() {
        HybridKeyProperties properties = new HybridKeyProperties();
        Map<String, HybridKeyProperties.KeyDefinition> definitions = new LinkedHashMap<>();
        definitions.put("null-alg", definition(null));
        definitions.put("blank-alg", definition("   "));
        definitions.put("empty-alg", definition(""));
        properties.setKeys(definitions);

        assertThat(properties.contentAlgorithm("null-alg"))
                .isEqualTo(HybridKeyProperties.DEFAULT_CONTENT_ALGORITHM);
        assertThat(properties.contentAlgorithm("blank-alg"))
                .isEqualTo(HybridKeyProperties.DEFAULT_CONTENT_ALGORITHM);
        assertThat(properties.contentAlgorithm("empty-alg"))
                .isEqualTo(HybridKeyProperties.DEFAULT_CONTENT_ALGORITHM);
    }

    @Test
    void trimsExplicitContentAlgorithmAndHandlesNullKeysMap() {
        HybridKeyProperties properties = new HybridKeyProperties();
        properties.setKeys(Map.of("partner", definition("  SM4_GCM  ")));

        assertThat(properties.contentAlgorithm("partner")).isEqualTo("SM4_GCM");

        properties.setKeys(null);
        assertThat(properties.getKeys()).isEmpty();
        assertThat(properties.contentAlgorithm("partner"))
                .isEqualTo(HybridKeyProperties.DEFAULT_CONTENT_ALGORITHM);
    }

    private HybridKeyProperties.KeyDefinition definition(String contentAlgorithm) {
        HybridKeyProperties.KeyDefinition definition = new HybridKeyProperties.KeyDefinition();
        definition.setContentAlgorithm(contentAlgorithm);
        return definition;
    }
}
