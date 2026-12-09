package com.cu.sso.application.saml;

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
import javax.sql.DataSource;
import com.cu.sso.core.id.SnowflakeIdGenerator;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.X509v3CertificateBuilder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * SAML IdP 签名密钥服务：首次启动生成 RSA 2048 自签证书并持久化，
 * 后续启动复用同一密钥，保证 metadata 中的证书不会随重启变化。
 *
 * <p>私钥保存在宿主中央 schema 的 `saml_idp_signing_key` 表中；本类不提供任何把私钥写入日志或响应的能力。</p>
 *
 * @author kewen
 * @since 2026-12-07
 */
public class SamlIdpKeyService {

    private static final String KEY_TYPE = "saml-idp-signing-key";

    /** SAML 插件专用的雪花生成器；worker 使用与宿主不同的固定值。 */
    private static final SnowflakeIdGenerator ID_GENERATOR = new SnowflakeIdGenerator(31, 1);

    /** 宿主数据访问。 */
    private final JdbcClient jdbcClient;

    /** 当前签名密钥。 */
    private final SamlIdpKey key;

    public SamlIdpKeyService(DataSource dataSource) {
        this.jdbcClient = JdbcClient.create(dataSource);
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
        return generateAndStore();
    }

    /** 从宿主持久表读取密钥。 */
    private Optional<SamlIdpKey> find() {
        return jdbcClient.sql("SELECT private_key, certificate FROM saml_idp_signing_key WHERE key_type = :keyType")
                .param("keyType", KEY_TYPE)
                .query((rs, rowNum) -> new StoredKey(rs.getString("private_key"), rs.getString("certificate")))
                .optional()
                .map(stored -> parse(stored.privateKey(), stored.certificate()));
    }

    /** 生成密钥与自签证书并写入插件私有表。 */
    private SamlIdpKey generateAndStore() {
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

            String privateKeyBase64 = Base64.getEncoder().encodeToString(keyPair.getPrivate().getEncoded());
            String certificateBase64 = Base64.getEncoder().encodeToString(certificate.getEncoded());
            long now = Instant.now().toEpochMilli();
            jdbcClient.sql("""
                            INSERT IGNORE INTO saml_idp_signing_key
                              (id, key_type, private_key, certificate, create_time, update_time)
                            VALUES (:id, :keyType, :privateKey, :certificate, :createTime, :updateTime)
                            """)
                    .param("id", ID_GENERATOR.nextId())
                    .param("keyType", KEY_TYPE)
                    .param("privateKey", privateKeyBase64)
                    .param("certificate", certificateBase64)
                    .param("createTime", now)
                    .param("updateTime", now)
                    .update();

            // 并发启动时另一个实例可能先写入；以数据库中的值为准。
            return find().orElseGet(() -> new SamlIdpKey(
                    keyPair.getPrivate(), certificate, certificateBase64));
        } catch (Exception e) {
            throw new IllegalStateException("Unable to initialize SAML IdP signing key", e);
        }
    }

    /** 把数据库中的 Base64 私钥与证书还原为对象。 */
    private SamlIdpKey parse(String privateKeyBase64, String certificateBase64) {
        try {
            byte[] privateKeyBytes = Base64.getDecoder().decode(privateKeyBase64);
            PrivateKey privateKey = KeyFactory.getInstance("RSA")
                    .generatePrivate(new PKCS8EncodedKeySpec(privateKeyBytes));
            byte[] certificateBytes = Base64.getDecoder().decode(certificateBase64);
            X509Certificate certificate = (X509Certificate) CertificateFactory.getInstance("X.509")
                    .generateCertificate(new ByteArrayInputStream(certificateBytes));
            return new SamlIdpKey(privateKey, certificate, certificateBase64);
        } catch (Exception e) {
            throw new IllegalStateException("Unable to load SAML IdP signing key", e);
        }
    }

    /** 数据库中的密钥原文。 */
    private record StoredKey(String privateKey, String certificate) {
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
