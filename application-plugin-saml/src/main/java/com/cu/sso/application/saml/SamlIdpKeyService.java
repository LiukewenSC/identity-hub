package com.cu.sso.application.saml;

import com.cu.sso.application.core.host.ApplicationPluginStateStore;
import java.io.ByteArrayInputStream;
import java.math.BigInteger;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.Security;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Date;
import java.util.Optional;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.X509v3CertificateBuilder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * SAML IdP 签名密钥服务：首次启动生成 RSA 2048 自签证书并写入宿主持久状态，
 * 后续启动复用同一密钥，保证 metadata 中的证书不会随重启变化。
 *
 * <p>私钥只以不透明状态值保存在宿主 {@code plugin_state}；本类不提供任何把私钥
 * 写入日志或响应的能力。多实例并发首次启动通过 {@code putIfAbsent} 竞争，
 * 未写入成功的节点读取获胜值，避免不同节点发布不同证书。</p>
 *
 * @author kewen
 * @since 2026-12-07
 */
public class SamlIdpKeyService {

    /** 插件标识。 */
    private static final String PLUGIN_ID = SamlApplicationPlugin.PLUGIN_ID;

    /** 当前只实现全局作用域；多租户后续使用 tenant:&lt;id&gt;。 */
    private static final String STATE_SCOPE = "global";

    /** SAML IdP 签名密钥的状态键。 */
    private static final String STATE_KEY = "saml-idp-signing";

    /** 宿主插件状态存储。 */
    private final ApplicationPluginStateStore stateStore;

    /** JSON 处理器。 */
    private final ObjectMapper objectMapper;

    /** 当前签名密钥。 */
    private final SamlIdpKey key;

    public SamlIdpKeyService(ApplicationPluginStateStore stateStore, ObjectMapper objectMapper) {
        this.stateStore = stateStore;
        this.objectMapper = objectMapper;
        this.key = initialize();
    }

    /** 返回当前签名密钥。 */
    public SamlIdpKey key() {
        return key;
    }

    /** 返回当前签名证书的 Base64 DER。 */
    public String certificateBase64() {
        return key.certificateBase64();
    }

    /** 初始化并加载或生成密钥。 */
    private synchronized SamlIdpKey initialize() {
        Optional<SamlIdpKey> existing = find();
        if (existing.isPresent()) {
            return existing.get();
        }
        SamlIdpKey generated = generate();
        if (stateStore.putIfAbsent(PLUGIN_ID, STATE_SCOPE, STATE_KEY, serialize(generated))) {
            return generated;
        }
        // 并发启动时另一个节点可能先写入；必须以已持久化的密钥为准，避免证书分叉。
        return find().orElseThrow(() -> new IllegalStateException("Unable to load SAML IdP signing key"));
    }

    /** 从宿主状态存储读取密钥。 */
    private Optional<SamlIdpKey> find() {
        return stateStore.get(PLUGIN_ID, STATE_SCOPE, STATE_KEY).map(this::parse);
    }

    /** 生成 RSA 2048 密钥与自签证书。 */
    private SamlIdpKey generate() {
        try {
            Security.addProvider(new BouncyCastleProvider());
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair keyPair = generator.generateKeyPair();

            X500Name subject = new X500Name("CN=identity-hub-saml,O=Identity Hub,C=CN");
            Date notBefore = Date.from(Instant.now().minus(1, ChronoUnit.MINUTES));
            Date notAfter = Date.from(Instant.now().plus(3650, ChronoUnit.DAYS));
            X509v3CertificateBuilder builder = new JcaX509v3CertificateBuilder(
                    subject,
                    BigInteger.valueOf(System.currentTimeMillis()),
                    notBefore,
                    notAfter,
                    subject,
                    keyPair.getPublic());
            ContentSigner signer = new JcaContentSignerBuilder("SHA256withRSA").build(keyPair.getPrivate());
            X509Certificate certificate = new JcaX509CertificateConverter()
                    .getCertificate(builder.build(signer));

            String certificateBase64 = Base64.getEncoder().encodeToString(certificate.getEncoded());
            return new SamlIdpKey(keyPair.getPrivate(), certificate, certificateBase64);
        } catch (Exception e) {
            throw new IllegalStateException("Unable to initialize SAML IdP signing key", e);
        }
    }

    /** 把密钥序列化为不透明 JSON bundle；宿主不解释其内容。 */
    private String serialize(SamlIdpKey key) {
        ObjectNode root = objectMapper.createObjectNode();
        root.put("privateKey", Base64.getEncoder().encodeToString(key.privateKey().getEncoded()));
        root.put("certificate", key.certificateBase64());
        try {
            return objectMapper.writeValueAsString(root);
        } catch (Exception e) {
            throw new IllegalStateException("Unable to persist SAML IdP signing key", e);
        }
    }

    /** 把状态存储中的 JSON bundle 还原为密钥对象；失败不输出密钥内容。 */
    private SamlIdpKey parse(String json) {
        try {
            JsonNode root = objectMapper.readTree(json);
            if (root == null || !root.isObject()) {
                throw new IllegalStateException("Invalid SAML IdP signing key");
            }
            String privateKeyBase64 = requiredText(root, "privateKey");
            String certificateBase64 = requiredText(root, "certificate");
            byte[] privateKeyBytes = Base64.getDecoder().decode(privateKeyBase64);
            PrivateKey privateKey = KeyFactory.getInstance("RSA")
                    .generatePrivate(new PKCS8EncodedKeySpec(privateKeyBytes));
            byte[] certificateBytes = Base64.getDecoder().decode(certificateBase64);
            X509Certificate certificate = (X509Certificate) CertificateFactory.getInstance("X.509")
                    .generateCertificate(new ByteArrayInputStream(certificateBytes));
            return new SamlIdpKey(privateKey, certificate, certificateBase64);
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Unable to load SAML IdP signing key", e);
        }
    }

    private String requiredText(JsonNode root, String field) {
        JsonNode value = root.get(field);
        if (value == null || !value.isString() || value.asString().isBlank()) {
            throw new IllegalStateException("Invalid SAML IdP signing key");
        }
        return value.asString();
    }

    /**
     * 当前 IdP 签名密钥与证书。
     *
     * @param privateKey 私钥
     * @param certificate X.509 证书
     * @param certificateBase64 证书的 Base64 DER
     * @author kewen
     * @since 2026-12-07
     */
    public record SamlIdpKey(PrivateKey privateKey, X509Certificate certificate, String certificateBase64) {
    }
}
