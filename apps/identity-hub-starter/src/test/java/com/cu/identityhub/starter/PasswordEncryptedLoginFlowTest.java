package com.cu.identityhub.starter;

import com.cu.identityhub.crypto.AsymmetricEncryptionService;
import com.cu.identityhub.crypto.internal.asymmetric.AsymmetricKeyProperties;
import com.cu.identityhub.crypto.internal.asymmetric.AsymmetricKeyRing;
import com.cu.identityhub.crypto.internal.asymmetric.DefaultAsymmetricEncryptionService;
import com.cu.identityhub.crypto.internal.asymmetric.algorithm.AsymmetricAlgorithmRegistry;
import com.cu.identityhub.crypto.internal.asymmetric.algorithm.sm2.Sm2EncryptionAlgorithm;
import com.cu.identityhub.kernel.application.service.ApplicationAuthorizationService;
import com.cu.identityhub.test.support.MySqlTestSchema;
import org.bouncycastle.asn1.gm.GMNamedCurves;
import org.bouncycastle.asn1.x9.X9ECParameters;
import org.bouncycastle.crypto.AsymmetricCipherKeyPair;
import org.bouncycastle.crypto.generators.ECKeyPairGenerator;
import org.bouncycastle.crypto.params.ECDomainParameters;
import org.bouncycastle.crypto.params.ECKeyGenerationParameters;
import org.bouncycastle.crypto.util.PrivateKeyInfoFactory;
import org.bouncycastle.crypto.util.SubjectPublicKeyInfoFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import jakarta.servlet.http.Cookie;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 完整装配下验证账号密码登录 SM2 加密流程：公钥导出、加密凭据登录、明文凭据拒绝与保留旧版本私钥解密。
 *
 * @author kewen
 * @since 2026-12-31
 */
@SpringBootTest
class PasswordEncryptedLoginFlowTest {

    private static final MySqlTestSchema SCHEMA = MySqlTestSchema.create();
    private static final GeneratedKey V1 = sm2Key();
    private static final GeneratedKey V2 = sm2Key();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", SCHEMA::jdbcUrl);
        registry.add("spring.datasource.username", SCHEMA::username);
        registry.add("spring.datasource.password", SCHEMA::password);
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "1");
        registry.add("identity-hub.crypto.asymmetric.keys.login-credential.algorithm", () -> "SM2");
        registry.add("identity-hub.crypto.asymmetric.keys.login-credential.active-key-id", () -> "login-v2");
        registry.add("identity-hub.crypto.asymmetric.keys.login-credential.required", () -> "true");
        registry.add("identity-hub.crypto.asymmetric.keys.login-credential.materials.login-v1.private-key",
                () -> V1.privateKeyBase64());
        registry.add("identity-hub.crypto.asymmetric.keys.login-credential.materials.login-v1.public-key",
                () -> V1.publicKeyBase64());
        registry.add("identity-hub.crypto.asymmetric.keys.login-credential.materials.login-v2.private-key",
                () -> V2.privateKeyBase64());
        registry.add("identity-hub.crypto.asymmetric.keys.login-credential.materials.login-v2.public-key",
                () -> V2.publicKeyBase64());
    }

    @AfterAll
    static void dropSchema() {
        SCHEMA.close();
    }

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private ApplicationAuthorizationService authorizationService;

    @Autowired
    private AsymmetricEncryptionService encryptionService;

    @Autowired
    private ObjectMapper objectMapper;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    }

    @Test
    void exportsActivePublicKeyAndAcceptsOnlyEncryptedCredential() throws Exception {
        mvc.perform(get("/api/open/v2.0/public/login/credential-key"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.keyName").value("login-credential"))
                .andExpect(jsonPath("$.data.keyId").value("login-v2"))
                .andExpect(jsonPath("$.data.algorithm").value("SM2"))
                .andExpect(jsonPath("$.data.publicKey").value(V2.publicKeyBase64()))
                .andExpect(jsonPath("$.data.privateKey").doesNotExist());

        LoginFlow flow = startLoginFlow();
        mvc.perform(post("/api/bff/v2.0/public/authenticate/password/authenticate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .cookie(flow.bindingCookie())
                        .content("""
                                {"traceId":"%s","credential":{"type":"password",
                                  "values":{"username":"admin","password":"admin123"}}}
                                """.formatted(flow.traceId())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIAL"));

        String payload = "{\"traceId\":\"" + flow.traceId()
                + "\",\"username\":\"admin\",\"password\":\"admin123\"}";
        String envelope = encryptionService.encryptText("login-credential", payload);
        assertThat(envelope).startsWith("iha1.SM2.login-credential.login-v2.");
        mvc.perform(post("/api/bff/v2.0/public/authenticate/password/authenticate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .cookie(flow.bindingCookie())
                        .content("""
                                {"traceId":"%s","credential":{"type":"password",
                                  "values":{"encryptedCredential":"%s"}}}
                                """.formatted(flow.traceId(), envelope)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.username").value("admin"))
                .andExpect(jsonPath("$.data.traceId").value(flow.traceId()));
    }

    @Test
    void decryptsOldVersionEnvelopeWhileActiveVersionRotated() throws Exception {
        LoginFlow flow = startLoginFlow();
        DefaultAsymmetricEncryptionService v1Only = v1OnlyEncryptionService();
        String payload = "{\"traceId\":\"" + flow.traceId()
                + "\",\"username\":\"admin\",\"password\":\"admin123\"}";
        String oldEnvelope = v1Only.encryptText("login-credential", payload);
        assertThat(oldEnvelope).startsWith("iha1.SM2.login-credential.login-v1.");

        mvc.perform(post("/api/bff/v2.0/public/authenticate/password/authenticate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .cookie(flow.bindingCookie())
                        .content("""
                                {"traceId":"%s","credential":{"type":"password",
                                  "values":{"encryptedCredential":"%s"}}}
                                """.formatted(flow.traceId(), oldEnvelope)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.username").value("admin"));
    }

    private LoginFlow startLoginFlow() throws Exception {
        MockHttpServletRequest authorizeRequest = new MockHttpServletRequest("GET", "/application/oidc/authorize");
        authorizeRequest.setServerName("localhost");
        authorizeRequest.setServerPort(9001);
        authorizeRequest.addParameter("client_id", "identity-hub-admin");
        authorizeRequest.addParameter("redirect_uri", "/frontend/admin/#/oidc/callback");
        authorizeRequest.addParameter("response_type", "code");
        authorizeRequest.addParameter("state", "state-" + UUID.randomUUID());
        authorizeRequest.addParameter("nonce", "nonce-" + UUID.randomUUID());
        authorizeRequest.addParameter("scope", "openid profile email");
        MockHttpServletResponse authorizeResponse = new MockHttpServletResponse();
        authorizationService.authorize("oidc", authorizeRequest, authorizeResponse);

        String redirect = authorizeResponse.getRedirectedUrl();
        assertThat(redirect).contains("loginStateId=LS_");
        String loginStateId = redirect.substring(redirect.indexOf("loginStateId=") + "loginStateId=".length());
        Cookie bindingCookie = cookie(authorizeResponse, "idaas_login_flow");
        assertThat(bindingCookie).isNotNull();

        MvcResult begin = mvc.perform(get("/api/open/v2.0/public/login/begin_first_auth")
                        .param("loginStateId", loginStateId)
                        .param("authenticationPluginInstanceId", "password")
                        .cookie(bindingCookie))
                .andExpect(status().isOk())
                .andReturn();
        String traceId = objectMapper.readTree(begin.getResponse().getContentAsString())
                .get("data").get("traceId").asString();
        return new LoginFlow(bindingCookie, traceId);
    }

    private Cookie cookie(MockHttpServletResponse response, String name) {
        for (Cookie cookie : response.getCookies()) {
            if (name.equals(cookie.getName())) {
                return cookie;
            }
        }
        return null;
    }

    private DefaultAsymmetricEncryptionService v1OnlyEncryptionService() {
        AsymmetricKeyProperties.KeyMaterial material = new AsymmetricKeyProperties.KeyMaterial();
        material.setPrivateKey(V1.privateKeyBase64());
        material.setPublicKey(V1.publicKeyBase64());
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

    private static GeneratedKey sm2Key() {
        try {
            X9ECParameters parameters = GMNamedCurves.getByName("sm2p256v1");
            ECDomainParameters domain = new ECDomainParameters(parameters);
            ECKeyPairGenerator generator = new ECKeyPairGenerator();
            generator.init(new ECKeyGenerationParameters(domain, new SecureRandom()));
            AsymmetricCipherKeyPair keyPair = generator.generateKeyPair();
            return new GeneratedKey(
                    PrivateKeyInfoFactory.createPrivateKeyInfo(keyPair.getPrivate()).getEncoded(),
                    SubjectPublicKeyInfoFactory.createSubjectPublicKeyInfo(keyPair.getPublic()).getEncoded());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * 登录流程夹具：浏览器绑定 Cookie 与一次性认证轨迹 ID。
     *
     * @param bindingCookie 登录态绑定 Cookie
     * @param traceId       认证轨迹 ID
     * @author kewen
     * @since 2026-12-31
     */
    private record LoginFlow(Cookie bindingCookie, String traceId) {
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

        private String privateKeyBase64() {
            return Base64.getEncoder().encodeToString(privateDer);
        }

        private String publicKeyBase64() {
            return Base64.getEncoder().encodeToString(publicDer);
        }
    }
}
