package com.cu.identityhub.kernel.internalclient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cu.identityhub.plugin.application.oauth2.support.OAuth2ApplicationConfigParser;
import com.cu.identityhub.plugin.application.oidc.OidcApplicationConfigParser;
import com.cu.identityhub.plugin.application.oidc.OidcIdTokenVerifier;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.host.application.domain.ApplicationPluginInstanceBo;
import com.cu.identityhub.host.application.ApplicationInstanceQueryService;
import com.cu.identityhub.kernel.config.AppProperties;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.cu.identityhub.host.userdirectory.UserView;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

/**
 * 内部应用登录客户端的协议级测试：以真实回环 HTTP 桩提供 token/discovery/JWKS，
 * 覆盖换码成功与 state、nonce、过期、签名失败等拒绝路径。
 *
 * @author kewen
 * @since 2026-12-11
 */
class InternalAppLoginClientTest {

    /** HTTP 桩服务与基址由 @BeforeAll 启动，避免输入输出重定向。 */
    private static HttpServer server;

    /** 桩基址（同时用作期望 issuer）。 */
    private static String baseUrl;

    /** OIDC 签名密钥对（JWKS 发布其公钥）。 */
    private static KeyPair signingKeyPair;

    /** 攻击者密钥对：kid 与服务端相同但签名无效。 */
    private static KeyPair attackerKeyPair;

    /** 待签发 id_token 的声明定制器，由各用例在调用前设置。 */
    private static final AtomicReference<Consumer<JWTClaimsSet.Builder>> CLAIMS_CUSTOMIZER =
            new AtomicReference<>(builder -> {
            });

    /** 待签发 id_token 使用的密钥对，由各用例在调用前设置。 */
    private static final AtomicReference<KeyPair> SIGNING_KEY = new AtomicReference<>();

    /** token 端点收到的 Authorization 头，供成功用例断言客户端认证。 */
    private static final AtomicReference<String> LAST_AUTHORIZATION = new AtomicReference<>();

    /** 被测客户端。 */
    private InternalAppLoginClient client;

    /** 会话存储模拟对象。 */
    private InternalAppSessionStore sessionStore;

    /** 已保存会话（以会话 ID 为键）。 */
    private final Map<String, InternalAppSession> sessions = new HashMap<>();

    @BeforeAll
    static void startStubServer() throws Exception {
        signingKeyPair = generateKeyPair();
        attackerKeyPair = generateKeyPair();
        SIGNING_KEY.set(signingKeyPair);
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        server.createContext("/application/oidc/token", exchange -> {
            LAST_AUTHORIZATION.set(exchange.getRequestHeaders().getFirst("Authorization"));
            exchange.getRequestBody().readAllBytes();
            String body;
            try {
                body = "{\"access_token\":\"at-test\",\"token_type\":\"Bearer\",\"expires_in\":3600,"
                        + "\"id_token\":\"" + issueIdToken() + "\"}";
            } catch (Exception e) {
                exchange.sendResponseHeaders(500, -1);
                exchange.close();
                return;
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.createContext("/.well-known/openid-configuration", exchange -> {
            String body = "{\"issuer\":\"" + baseUrl + "\",\"jwks_uri\":\"" + baseUrl + "/application/oidc/jwks\"}";
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.createContext("/application/oidc/jwks", exchange -> {
            RSAKey publicKey = new RSAKey.Builder((RSAPublicKey) signingKeyPair.getPublic())
                    .keyID("test-kid").build();
            byte[] bytes = new JWKSet(publicKey).toString().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    @AfterAll
    static void stopStubServer() {
        server.stop(0);
    }

    @BeforeEach
    void setUp() {
        CLAIMS_CUSTOMIZER.set(builder -> {
        });
        SIGNING_KEY.set(signingKeyPair);
        LAST_AUTHORIZATION.set(null);
        sessions.clear();

        ApplicationInstanceQueryService repository = mock(ApplicationInstanceQueryService.class);
        ApplicationPluginInstanceBo instance = new ApplicationPluginInstanceBo();
        instance.setApplicationPluginInstanceId("identity-hub-admin");
        instance.setApplicationPluginId("oidc");
        instance.setApplicationPluginInstanceKey("identity-hub-admin");
        instance.setName("管理端");
        instance.setEnabled(true);
        instance.setApplicationPluginAttributes(
                "{\"clientSecret\":\"identity-hub-admin-secret\","
                        + "\"redirectUris\":[\"/frontend/admin/#/oidc/callback\"],\"scopes\":[\"openid\"]}");
        when(repository.findEnabledByInstanceId("identity-hub-admin"))
                .thenReturn(Optional.of(instance));

        UserView user = mock(UserView.class);
        when(user.getId()).thenReturn(30001L);
        UserDirectory userDirectory = mock(UserDirectory.class);
        when(userDirectory.findByEmployeeNo("E0001")).thenReturn(Optional.of(user));

        sessionStore = mock(InternalAppSessionStore.class);
        doAnswer(invocation -> {
            InternalAppSession session = invocation.getArgument(0);
            sessions.put(session.getSessionId(), session);
            return null;
        }).when(sessionStore).save(any());
        when(sessionStore.find(eq(InternalAppEnd.ADMIN), anyString())).thenAnswer(invocation -> {
            String sessionId = invocation.getArgument(1);
            InternalAppSession found = sessions.get(sessionId);
            return found == null ? Optional.empty() : Optional.of(found);
        });

        InternalAppProperties properties = new InternalAppProperties();
        properties.setIssuerBaseUrl(baseUrl);
        AppProperties appProperties = new AppProperties();
        appProperties.setSessionTtlSeconds(7200);
        ObjectMapper objectMapper = new ObjectMapper();
        client = new DefaultInternalAppLoginClient(
                repository,
                new OidcApplicationConfigParser(new OAuth2ApplicationConfigParser(objectMapper), objectMapper),
                new OidcIdTokenVerifier(objectMapper),
                properties,
                sessionStore,
                userDirectory,
                objectMapper,
                appProperties);
    }

    @Test
    void exchangeSucceedsAndCreatesSession() {
        ExchangeResult result = exchange("nonce-1", "state-1", "state-1");

        assertThat(result.sub()).isEqualTo("E0001");
        assertThat(result.name()).isEqualTo("Administrator");
        assertThat(result.sessionId()).startsWith("IAS_");
        String expectedBasic = "Basic " + Base64.getEncoder().encodeToString(
                "identity-hub-admin:identity-hub-admin-secret".getBytes(StandardCharsets.UTF_8));
        assertThat(LAST_AUTHORIZATION.get()).isEqualTo(expectedBasic);

        InternalAppSession saved = sessions.get(result.sessionId());
        assertThat(saved).isNotNull();
        assertThat(saved.getUserId()).isEqualTo(30001L);
        assertThat(client.validateSession(InternalAppEnd.ADMIN, result.sessionId())).isPresent();
    }

    @Test
    void exchangeStashesIdTokenHintServerSideAndLogoutUrlUsesIt() {
        ExchangeResult result = exchange("nonce-1", "state-1", "state-1");
        InternalAppSession saved = sessions.get(result.sessionId());

        // hint 只留在服务端会话记录里：ExchangeResult 的对外载荷不得携带它。
        assertThat(saved.getIdTokenHint()).isNotBlank();
        assertThat(result.toString()).doesNotContain(saved.getIdTokenHint());

        Optional<String> logoutUrl = client.logoutRedirectUrl(InternalAppEnd.ADMIN, result.sessionId());
        assertThat(logoutUrl).isPresent();
        assertThat(logoutUrl.get()).startsWith(baseUrl + "/application/oidc/logout?id_token_hint=");
        assertThat(logoutUrl.get()).contains("client_id=identity-hub-admin");
        // 本夹具未登记 postLogoutRedirectUris：不得拼出该参数（OP 将停在已登出页，不猜跳转目标）。
        assertThat(logoutUrl.get()).doesNotContain("post_logout_redirect_uri");
        assertThat(logoutUrl.get()).contains("&state=");

        // 未知会话没有可拼的地址。
        assertThat(client.logoutRedirectUrl(InternalAppEnd.ADMIN, "IAS_missing")).isEmpty();
    }

    @Test
    void exchangeRejectsMismatchedState() {
        assertThatThrownBy(() -> exchange("nonce-1", "state-1", "other-state"))
                .isInstanceOf(AuthenticationException.class);
        verify(sessionStore, never()).save(any());
    }

    @Test
    void exchangeRejectsMismatchedNonce() {
        CLAIMS_CUSTOMIZER.set(builder -> builder.claim("nonce", "different-nonce"));

        assertThatThrownBy(() -> exchange("nonce-1", "state-1", "state-1"))
                .isInstanceOf(AuthenticationException.class);
        verify(sessionStore, never()).save(any());
    }

    @Test
    void exchangeRejectsExpiredIdToken() {
        CLAIMS_CUSTOMIZER.set(builder -> builder.expirationTime(
                Date.from(Instant.now().minusSeconds(60))));

        assertThatThrownBy(() -> exchange("nonce-1", "state-1", "state-1"))
                .isInstanceOf(AuthenticationException.class);
        verify(sessionStore, never()).save(any());
    }

    @Test
    void exchangeRejectsBadSignature() {
        SIGNING_KEY.set(attackerKeyPair);

        assertThatThrownBy(() -> exchange("nonce-1", "state-1", "state-1"))
                .isInstanceOf(AuthenticationException.class);
        verify(sessionStore, never()).save(any());
    }

    private ExchangeResult exchange(String nonce, String state, String expectedState) {
        return client.exchange(InternalAppEnd.ADMIN, "code-1",
                "/frontend/admin/#/oidc/callback", nonce, state, expectedState);
    }

    private static KeyPair generateKeyPair() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        return generator.generateKeyPair();
    }

    /** 按当前用例的定制与签名密钥签发 id_token。 */
    private static String issueIdToken() throws Exception {
        KeyPair keyPair = SIGNING_KEY.get();
        RSAKey key = new RSAKey.Builder((RSAPublicKey) keyPair.getPublic())
                .privateKey((RSAPrivateKey) keyPair.getPrivate())
                .keyID("test-kid")
                .build();
        Instant now = Instant.now();
        JWTClaimsSet.Builder builder = new JWTClaimsSet.Builder()
                .subject("E0001")
                .issuer(baseUrl)
                .audience("identity-hub-admin")
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(300)))
                .claim("nonce", "nonce-1")
                .claim("employee_no", "E0001")
                .claim("name", "Administrator")
                .claim("email", "admin@example.com");
        CLAIMS_CUSTOMIZER.get().accept(builder);
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256)
                .keyID("test-kid").build(), builder.build());
        jwt.sign(new RSASSASigner(key));
        return jwt.serialize();
    }
}
