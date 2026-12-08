package com.cu.sso.application.saml;

import java.nio.file.Path;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 SAML IdP 签名密钥首次生成、持久化与跨实例复用。
 *
 * @author kewen
 * @since 2026-12-07
 */
class SamlIdpKeyServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void generatesKeyAndReusesItFromDatabase() {
        DataSource dataSource = SamlTestSupport.sqlite(tempDir.resolve("idp-key.db"));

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
        Path database = tempDir.resolve("restart-key.db");
        SamlIdpKeyService first = new SamlIdpKeyService(SamlTestSupport.sqlite(database));
        String certificate = first.certificateBase64();
        byte[] privateKey = first.key().privateKey().getEncoded();

        // 模拟进程重启：内存缓存清空，但签名密钥仍从插件私有表恢复。
        SamlIdpKeyService restarted = new SamlIdpKeyService(SamlTestSupport.sqlite(database));

        assertThat(restarted.certificateBase64()).isEqualTo(certificate);
        assertThat(restarted.key().privateKey().getEncoded()).isEqualTo(privateKey);
    }

    @Test
    void certificateIsCurrentlyValid() throws Exception {
        DataSource dataSource = SamlTestSupport.sqlite(tempDir.resolve("valid-key.db"));
        SamlIdpKeyService service = new SamlIdpKeyService(dataSource);

        service.key().certificate().checkValidity();
        assertThat(service.certificateBase64()).isNotBlank();
    }
}
