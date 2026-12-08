package com.cu.sso.application.oidc;

import com.cu.sso.application.core.host.ApplicationRegistry;
import com.cu.sso.application.core.host.ApplicationUserDirectory;
import com.cu.sso.application.core.model.ApplicationPluginInstanceView;
import com.cu.sso.application.core.model.ApplicationUserView;
import com.cu.sso.application.oauth2.support.OAuth2ApplicationConfigParser;
import com.cu.sso.application.oauth2.support.OAuth2ProtocolSupport;
import com.cu.sso.application.oauth2.support.OAuth2TokenEndpointService;
import com.cu.sso.application.oauth2.support.OAuth2UserInfoService;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证 OIDC token、userinfo、JWKS 与 Discovery 端点。
 */
class OidcEndpointTest {

    @TempDir
    Path tempDir;

    private OAuth2ProtocolSupport protocolSupport;
    private OidcKeyService keyService;
    private OidcTokenService tokenService;
    private ApplicationPluginInstanceView application;
    private MockMvc tokenMvc;
    private MockMvc userInfoMvc;
    private MockMvc discoveryMvc;
    private MockMvc jwksMvc;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() throws Exception {
        Path database = Files.createTempFile(tempDir, "oidc-endpoint", ".db");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:sqlite:" + database.toAbsolutePath());
        protocolSupport = new OAuth2ProtocolSupport(dataSource, 300, 3600);
        objectMapper = new ObjectMapper();
        keyService = new OidcKeyService();
        application = new ApplicationPluginInstanceView("app_oidc", "client", "oidc", "OIDC App",
                "{\"clientSecret\":\"secret\",\"redirectUris\":[\"http://localhost:8080/callback\"],"
                        + "\"scopes\":[\"openid\",\"profile\"]}");

        ApplicationRegistry registry = new ApplicationRegistry() {
            @Override
            public Optional<ApplicationPluginInstanceView> findByApplicationPluginInstanceId(String applicationId) {
                return "app_oidc".equals(applicationId) ? Optional.of(application) : Optional.empty();
            }

            @Override
            public Optional<ApplicationPluginInstanceView> findByApplicationPluginIdAndKey(String pluginId, String applicationKey) {
                return "oidc".equals(pluginId) && "client".equals(applicationKey)
                        ? Optional.of(application) : Optional.empty();
            }

            @Override
            public Optional<ApplicationPluginInstanceView> findDefault() {
                return Optional.empty();
            }
        };
        OAuth2TokenEndpointService sharedTokenService = new OAuth2TokenEndpointService(
                protocolSupport, registry, new OAuth2ApplicationConfigParser(objectMapper));
        ApplicationUserDirectory userDirectory = userId -> Optional.of(
                new ApplicationUserView(1L, "E0001", "admin", "Administrator", "admin@example.com",
                        "13800000001", "D001", List.of("D001")));
        tokenService = new OidcTokenService(sharedTokenService, protocolSupport, keyService,
                userDirectory, objectMapper, 300);
        OAuth2UserInfoService userInfoService = new OAuth2UserInfoService(protocolSupport, userDirectory);

        tokenMvc = MockMvcBuilders.standaloneSetup(new OidcTokenController(tokenService)).build();
        userInfoMvc = MockMvcBuilders.standaloneSetup(new OidcUserInfoController(userInfoService)).build();
        discoveryMvc = MockMvcBuilders.standaloneSetup(new OidcDiscoveryController()).build();
        jwksMvc = MockMvcBuilders.standaloneSetup(new OidcJwksController(keyService)).build();
    }

    @Test
    void tokenEndpointReturnsVerifiableIdToken() throws Exception {
        String code = issueCode();
        String basic = "Basic " + Base64.getEncoder()
                .encodeToString("client:secret".getBytes(StandardCharsets.UTF_8));

        String response = tokenMvc.perform(post("/application/oidc/token")
                        .header("Authorization", basic)
                        .param("grant_type", "authorization_code")
                        .param("code", code)
                        .param("redirect_uri", "http://localhost:8080/callback"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.access_token").value(org.hamcrest.Matchers.startsWith("AT_")))
                .andExpect(jsonPath("$.token_type").value("Bearer"))
                .andExpect(jsonPath("$.id_token").isString())
                .andReturn().getResponse().getContentAsString();

        String idToken = objectMapper.readTree(response).get("id_token").asString();
        SignedJWT jwt = SignedJWT.parse(idToken);
        assertThat(jwt.verify(new RSASSAVerifier(keyService.publicKey()))).isTrue();
        assertThat(jwt.getJWTClaimsSet().getSubject()).isEqualTo("E0001");
        assertThat(jwt.getJWTClaimsSet().getStringClaim("employee_no")).isEqualTo("E0001");
        assertThat(jwt.getJWTClaimsSet().getStringClaim("dept_code")).isEqualTo("D001");
        assertThat(jwt.getJWTClaimsSet().getStringListClaim("dept_codes")).containsExactly("D001");
        assertThat(jwt.getJWTClaimsSet().getAudience()).containsExactly("client");
        assertThat(jwt.getJWTClaimsSet().getStringClaim("nonce")).isEqualTo("n1");
    }

    @Test
    void tokenEndpointRejectsWrongSecret() throws Exception {
        String code = issueCode();

        tokenMvc.perform(post("/application/oidc/token")
                        .param("grant_type", "authorization_code")
                        .param("code", code)
                        .param("client_id", "client")
                        .param("client_secret", "wrong"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_client"));
    }

    @Test
    void tokenEndpointRejectsReplay() throws Exception {
        String code = issueCode();
        String basic = "Basic " + Base64.getEncoder()
                .encodeToString("client:secret".getBytes(StandardCharsets.UTF_8));

        tokenMvc.perform(post("/application/oidc/token")
                        .header("Authorization", basic)
                        .param("grant_type", "authorization_code")
                        .param("code", code))
                .andExpect(status().isOk());
        tokenMvc.perform(post("/application/oidc/token")
                        .header("Authorization", basic)
                        .param("grant_type", "authorization_code")
                        .param("code", code))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_grant"));
    }

    @Test
    void tokenEndpointRejectsUnsupportedGrant() throws Exception {
        tokenMvc.perform(post("/application/oidc/token")
                        .param("grant_type", "client_credentials")
                        .param("client_id", "client")
                        .param("client_secret", "secret"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("unsupported_grant_type"));
    }

    @Test
    void userInfoMatchesIdTokenSubject() throws Exception {
        var token = protocolSupport.issueAccessToken("oidc", "client", 1L, "openid");

        userInfoMvc.perform(get("/application/oidc/userinfo")
                        .header("Authorization", "Bearer " + token.getToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sub").value("E0001"))
                .andExpect(jsonPath("$.employee_no").value("E0001"))
                .andExpect(jsonPath("$.dept_code").value("D001"))
                .andExpect(jsonPath("$.preferred_username").value("admin"));
    }

    @Test
    void userInfoRejectsInvalidToken() throws Exception {
        userInfoMvc.perform(get("/application/oidc/userinfo")
                        .header("Authorization", "Bearer AT_missing"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("invalid_token"));
    }

    @Test
    void discoveryPublishesIssuerAndEndpoints() throws Exception {
        discoveryMvc.perform(get("/.well-known/openid-configuration")
                        .with(request -> {
                            request.setServerPort(9001);
                            return request;
                        }))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.issuer").value("http://localhost:9001"))
                .andExpect(jsonPath("$.authorization_endpoint").value("http://localhost:9001/application/oidc/authorize"))
                .andExpect(jsonPath("$.token_endpoint").value("http://localhost:9001/application/oidc/token"))
                .andExpect(jsonPath("$.jwks_uri").value("http://localhost:9001/application/oidc/jwks"))
                .andExpect(jsonPath("$.userinfo_endpoint").value("http://localhost:9001/application/oidc/userinfo"))
                .andExpect(jsonPath("$.response_types_supported[0]").value("code"))
                .andExpect(jsonPath("$.id_token_signing_alg_values_supported[0]").value("RS256"));
    }

    @Test
    void jwksPublishesPublicKeyOnly() throws Exception {
        jwksMvc.perform(get("/application/oidc/jwks"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keys[0].kid").value(keyService.getKeyId()))
                .andExpect(jsonPath("$.keys[0].d").doesNotExist());
    }

    private String issueCode() {
        return protocolSupport.issueAuthorizationCode(
                "oidc", "client", 1L, "http://localhost:8080/callback",
                "state", "session", "{\"nonce\":\"n1\",\"scope\":\"openid\"}");
    }
}
