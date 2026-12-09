package com.cu.sso.application.saml;

import javax.sql.DataSource;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 SAML IdP 签名密钥首次生成、持久化与跨实例复用。
 *
 * @author kewen
 * @since 2026-12-07
 */
class SamlIdpKeyServiceTest {

    @Test
    void generatesKeyAndReusesItFromDatabase() {
        DataSource dataSource = SamlTestSupport.mysql();

        SamlIdpKeyService first = new SamlIdpKeyService(dataSource);
        SamlIdpKeyService second = new SamlIdpKeyService(dataSource);

        assertThat(first.key().privateKey().getAlgorithm()).isEqualTo("RSA");
        assertThat(first.key().certificate()).isNotNull();
        assertThat(first.key().certificate().getSubjectX500Principal().getName())
                .contains("CN=identity-hub-saml");
        assertThat(second.certificateBase64()).isEqualTo(first.certificateBase64());
    }

    @Test
    void certificateStaysStableAcrossRestartAndCacheLoss() {
        DataSource dataSource = SamlTestSupport.mysql();
        SamlIdpKeyService first = new SamlIdpKeyService(dataSource);
        String certificate = first.certificateBase64();
        byte[] privateKey = first.key().privateKey().getEncoded();

        // 模拟进程重启：内存缓存清空，但签名密钥仍从宿主持久表恢复。
        SamlIdpKeyService restarted = new SamlIdpKeyService(dataSource);

        assertThat(restarted.certificateBase64()).isEqualTo(certificate);
        assertThat(restarted.key().privateKey().getEncoded()).isEqualTo(privateKey);
    }

    @Test
    void certificateIsCurrentlyValid() throws Exception {
        DataSource dataSource = SamlTestSupport.mysql();
        SamlIdpKeyService service = new SamlIdpKeyService(dataSource);

        service.key().certificate().checkValidity();
        assertThat(service.certificateBase64()).isNotBlank();
    }
}
