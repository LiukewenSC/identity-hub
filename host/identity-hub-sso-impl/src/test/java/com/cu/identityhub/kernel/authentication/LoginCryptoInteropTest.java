package com.cu.identityhub.kernel.authentication;

import com.cu.identityhub.crypto.internal.asymmetric.AsymmetricKeyProperties;
import com.cu.identityhub.crypto.internal.asymmetric.AsymmetricKeyRing;
import com.cu.identityhub.crypto.internal.asymmetric.DefaultAsymmetricEncryptionService;
import com.cu.identityhub.crypto.internal.asymmetric.algorithm.AsymmetricAlgorithmRegistry;
import com.cu.identityhub.crypto.internal.asymmetric.algorithm.sm2.Sm2EncryptionAlgorithm;
import org.bouncycastle.asn1.gm.GMNamedCurves;
import org.bouncycastle.asn1.x9.X9ECParameters;
import org.bouncycastle.crypto.AsymmetricCipherKeyPair;
import org.bouncycastle.crypto.generators.ECKeyPairGenerator;
import org.bouncycastle.crypto.params.ECDomainParameters;
import org.bouncycastle.crypto.params.ECKeyGenerationParameters;
import org.bouncycastle.crypto.util.PrivateKeyInfoFactory;
import org.bouncycastle.crypto.util.SubjectPublicKeyInfoFactory;
import org.junit.jupiter.api.Test;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证前端 loginCrypto（sm-crypto）生成的 SM2 iha1 信封可被后端 AsymmetricEncryptionService 解密，
 * 并覆盖 C1 的 04 前缀、C1C3C2 布局与无填充 Base64URL 载荷编码。
 *
 * @author kewen
 * @since 2026-12-31
 */
class LoginCryptoInteropTest {

    @Test
    void frontendGeneratedSm2EnvelopeDecryptsWithBackendService() throws Exception {
        GeneratedKey key = sm2Key();
        String publicKeyBase64 = Base64.getEncoder().encodeToString(key.publicDer());
        String traceId = "trace-login-1";
        String username = "admin";
        String password = "admin-中文口令-1234567890";
        String requestJson = """
                {
                  "payload": {
                    "traceId": "%s",
                    "username": "%s",
                    "password": "%s"
                  },
                  "keyInfo": {
                    "keyName": "login-credential",
                    "keyId": "login-v1",
                    "algorithm": "SM2",
                    "publicKey": "%s"
                  }
                }
                """.formatted(traceId, username, password, publicKeyBase64);

        String envelope = runNodeHelper(requestJson);

        assertThat(envelope).startsWith("iha1.SM2.login-credential.login-v1.");
        assertThat(envelope).doesNotContain(username).doesNotContain(password);
        DefaultAsymmetricEncryptionService service = service(key);
        String decrypted = service.decryptText("login-credential", envelope);
        assertThat(decrypted).isEqualTo(
                "{\"traceId\":\"" + traceId + "\",\"username\":\"" + username
                        + "\",\"password\":\"" + password + "\"}");
    }

    private String runNodeHelper(String inputJson) throws Exception {
        Path root = Path.of("").toAbsolutePath();
        while (root != null && !Files.exists(root.resolve("frontend/scripts/encrypt-login-credential.mjs"))) {
            root = root.getParent();
        }
        assertThat(root).as("repo root with frontend helper").isNotNull();
        assertThat(Files.exists(root.resolve("frontend/node_modules/sm-crypto")))
                .as("frontend dependencies must be installed (npm install)")
                .isTrue();
        Path script = root.resolve("frontend/scripts/encrypt-login-credential.mjs");
        Process process = new ProcessBuilder("node", script.toString())
                .directory(root.toFile())
                .start();
        try (OutputStream stdin = process.getOutputStream()) {
            stdin.write(inputJson.getBytes(StandardCharsets.UTF_8));
        }
        String stdout = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
        String stderr = new String(process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8).trim();
        int exitCode = process.waitFor();
        assertThat(exitCode).as("node helper stderr: " + stderr).isZero();
        return stdout;
    }

    private DefaultAsymmetricEncryptionService service(GeneratedKey key) {
        AsymmetricKeyProperties.KeyMaterial material = new AsymmetricKeyProperties.KeyMaterial();
        material.setPrivateKey(Base64.getEncoder().encodeToString(key.privateDer()));
        material.setPublicKey(Base64.getEncoder().encodeToString(key.publicDer()));
        Map<String, AsymmetricKeyProperties.KeyMaterial> materials = new LinkedHashMap<>();
        materials.put("login-v1", material);
        AsymmetricKeyProperties.KeyDefinition definition = new AsymmetricKeyProperties.KeyDefinition();
        definition.setAlgorithm("SM2");
        definition.setActiveKeyId("login-v1");
        definition.setRequired(true);
        definition.setMaterials(materials);
        AsymmetricKeyProperties properties = new AsymmetricKeyProperties();
        Map<String, AsymmetricKeyProperties.KeyDefinition> keys = new LinkedHashMap<>();
        keys.put("login-credential", definition);
        properties.setKeys(keys);
        AsymmetricAlgorithmRegistry registry = new AsymmetricAlgorithmRegistry(
                List.of(new Sm2EncryptionAlgorithm()));
        return new DefaultAsymmetricEncryptionService(new AsymmetricKeyRing(properties, registry), registry);
    }

    private GeneratedKey sm2Key() throws Exception {
        X9ECParameters parameters = GMNamedCurves.getByName("sm2p256v1");
        ECDomainParameters domain = new ECDomainParameters(parameters);
        ECKeyPairGenerator generator = new ECKeyPairGenerator();
        generator.init(new ECKeyGenerationParameters(domain, new SecureRandom()));
        AsymmetricCipherKeyPair keyPair = generator.generateKeyPair();
        return new GeneratedKey(
                PrivateKeyInfoFactory.createPrivateKeyInfo(keyPair.getPrivate()).getEncoded(),
                SubjectPublicKeyInfoFactory.createSubjectPublicKeyInfo(keyPair.getPublic()).getEncoded());
    }

    /**
     * 测试用 SM2 密钥对 DER 编码材料。
     *
     * @param privateDer PKCS#8 DER 私钥
     * @param publicDer  X.509 SPKI DER 公钥
     * @author kewen
     * @since 2026-12-31
     */
    private record GeneratedKey(byte[] privateDer, byte[] publicDer) {
    }
}
