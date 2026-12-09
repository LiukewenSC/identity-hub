package com.cu.sso.application.saml;

import com.cu.sso.application.core.host.ApplicationPluginStateStore;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 SAML IdP 签名密钥首次生成、持久化、跨实例复用与并发竞争读回。
 *
 * @author kewen
 * @since 2026-12-07
 */
class SamlIdpKeyServiceTest {

    @Test
    void generatesKeyAndReusesItFromStateStore() {
        ApplicationPluginStateStore store = SamlTestSupport.stateStore();
        ObjectMapper objectMapper = new ObjectMapper();

        SamlIdpKeyService first = new SamlIdpKeyService(store, objectMapper);
        SamlIdpKeyService second = new SamlIdpKeyService(store, objectMapper);

        assertThat(first.key().privateKey().getAlgorithm()).isEqualTo("RSA");
        assertThat(first.key().certificate()).isNotNull();
        assertThat(first.key().certificate().getSubjectX500Principal().getName())
                .contains("CN=identity-hub-saml");
        assertThat(second.certificateBase64()).isEqualTo(first.certificateBase64());
        assertThat(second.key().privateKey().getEncoded()).isEqualTo(first.key().privateKey().getEncoded());
    }

    @Test
    void loadsWinningKeyWhenPutIfAbsentLosesRace() {
        ApplicationPluginStateStore seedStore = SamlTestSupport.stateStore();
        SamlIdpKeyService winner = new SamlIdpKeyService(seedStore, new ObjectMapper());
        String existingBundle = seedStore.get("saml", "global", "saml-idp-signing").orElseThrow();

        ApplicationPluginStateStore racingStore = new ApplicationPluginStateStore() {
            private int reads;

            @Override
            public Optional<String> get(String pluginId, String scope, String stateKey) {
                reads++;
                return reads == 1 ? Optional.empty() : Optional.of(existingBundle);
            }

            @Override
            public void put(String pluginId, String scope, String stateKey, String value) {
                throw new AssertionError("put must not be called during first initialization");
            }

            @Override
            public boolean putIfAbsent(String pluginId, String scope, String stateKey, String value) {
                return false;
            }
        };

        SamlIdpKeyService loser = new SamlIdpKeyService(racingStore, new ObjectMapper());

        assertThat(loser.certificateBase64()).isEqualTo(winner.certificateBase64());
        assertThat(loser.key().privateKey().getEncoded()).isEqualTo(winner.key().privateKey().getEncoded());
    }

    @Test
    void certificateIsCurrentlyValid() throws Exception {
        SamlIdpKeyService service = new SamlIdpKeyService(SamlTestSupport.stateStore(), new ObjectMapper());

        service.key().certificate().checkValidity();
        assertThat(service.certificateBase64()).isNotBlank();
    }
}
