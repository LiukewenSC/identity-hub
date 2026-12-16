package com.cu.identityhub.plugin.application.oauth2;

import com.cu.identityhub.plugin.application.core.host.ApplicationRegistry;
import com.cu.identityhub.plugin.application.core.host.ApplicationUserDirectory;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.core.model.ApplicationUserView;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2ApplicationConfigParser;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2ProtocolSupport;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2TokenEndpointService;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2UserInfoService;
import com.cu.identityhub.core.cache.MapCache;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.ObjectMapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证 OAuth2 token 与 userinfo 端点的兼容路径、Basic 认证与错误响应。
 */
class OAuth2EndpointControllerTest {

    private OAuth2ProtocolSupport protocolSupport;
    private OAuth2TokenEndpointService tokenService;
    private OAuth2UserInfoService userInfoService;
    private ApplicationPluginInstanceView application;
    private MockMvc tokenMvc;
    private MockMvc userInfoMvc;

    @BeforeEach
    void setUp() {
        protocolSupport = new OAuth2ProtocolSupport(new MapCache(), 300, 3600);
        application = new ApplicationPluginInstanceView("app_1", "client", "oauth2", "Demo App",
                "{\"clientSecret\":\"secret\",\"redirectUris\":[\"/callback\"],\"scopes\":[\"openid\"]}");
        ApplicationRegistry registry = new ApplicationRegistry() {
            @Override
            public Optional<ApplicationPluginInstanceView> findByApplicationPluginInstanceId(String applicationId) {
                return Optional.empty();
            }

            @Override
            public Optional<ApplicationPluginInstanceView> findByApplicationPluginIdAndKey(String pluginId, String applicationKey) {
                return "oauth2".equals(pluginId) && "client".equals(applicationKey)
                        ? Optional.of(application) : Optional.empty();
            }
        };
        tokenService = new OAuth2TokenEndpointService(
                protocolSupport, registry, new OAuth2ApplicationConfigParser(new ObjectMapper()),
                new ObjectMapper());
        ApplicationUserDirectory userDirectory = userId -> Optional.of(
                new ApplicationUserView(1L, "E0001", "admin", "Administrator", "admin@example.com",
                        "13800000001", "D001", List.of("D001")));
        userInfoService = new OAuth2UserInfoService(protocolSupport, userDirectory);
        tokenMvc = MockMvcBuilders
                .standaloneSetup(new OAuth2TokenController(tokenService, protocolSupport))
                .build();
        userInfoMvc = MockMvcBuilders
                .standaloneSetup(new OAuth2UserInfoController(userInfoService))
                .build();
    }

    @Test
    void tokenEndpointAcceptsBasicCredentialsAndLegacyPath() throws Exception {
        String code = issueCode();
        String basic = "Basic " + Base64.getEncoder()
                .encodeToString("client:secret".getBytes(StandardCharsets.UTF_8));

        tokenMvc.perform(post("/oauth/token")
                        .header("Authorization", basic)
                        .param("grant_type", "authorization_code")
                        .param("code", code)
                        .param("redirect_uri", "/callback"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.access_token").value(org.hamcrest.Matchers.startsWith("AT_")))
                .andExpect(jsonPath("$.token_type").value("Bearer"))
                .andExpect(jsonPath("$.scope").value("openid"));
    }

    @Test
    void tokenEndpointRejectsWrongSecret() throws Exception {
        String code = issueCode();

        tokenMvc.perform(post("/application/oauth2/token")
                        .param("grant_type", "authorization_code")
                        .param("code", code)
                        .param("client_id", "client")
                        .param("client_secret", "wrong"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_client"));
    }

    @Test
    void tokenEndpointRejectsUnsupportedGrant() throws Exception {
        tokenMvc.perform(post("/oauth/token")
                        .param("grant_type", "client_credentials")
                        .param("client_id", "client")
                        .param("client_secret", "secret"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("unsupported_grant_type"));
    }

    @Test
    void userInfoReturnsFullClaimsWhenProfileEmailPhoneGranted() throws Exception {
        var token = protocolSupport.issueAccessToken(
                "oauth2", "client", 1L, "openid profile email phone");

        userInfoMvc.perform(get("/oidc/userinfo")
                        .header("Authorization", "Bearer " + token.getToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sub").value("E0001"))
                .andExpect(jsonPath("$.employee_no").value("E0001"))
                .andExpect(jsonPath("$.dept_code").value("D001"))
                .andExpect(jsonPath("$.dept_codes[0]").value("D001"))
                .andExpect(jsonPath("$.preferred_username").value("admin"))
                .andExpect(jsonPath("$.name").value("Administrator"))
                .andExpect(jsonPath("$.email").value("admin@example.com"))
                .andExpect(jsonPath("$.phone_number").value("13800000001"));
    }

    @Test
    void userInfoReturnsOnlySubWhenOnlyOpenIdGranted() throws Exception {
        var token = protocolSupport.issueAccessToken("oauth2", "client", 1L, "openid");

        userInfoMvc.perform(get("/oidc/userinfo")
                        .header("Authorization", "Bearer " + token.getToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sub").value("E0001"))
                .andExpect(jsonPath("$.employee_no").doesNotExist())
                .andExpect(jsonPath("$.dept_code").doesNotExist())
                .andExpect(jsonPath("$.dept_codes").doesNotExist())
                .andExpect(jsonPath("$.preferred_username").doesNotExist())
                .andExpect(jsonPath("$.name").doesNotExist())
                .andExpect(jsonPath("$.email").doesNotExist())
                .andExpect(jsonPath("$.phone_number").doesNotExist());
    }

    @Test
    void userInfoReturnsOnlySubForLegacyTokenWithoutScope() throws Exception {
        var token = protocolSupport.issueAccessToken("oauth2", "client", 1L, null);

        userInfoMvc.perform(get("/oidc/userinfo")
                        .header("Authorization", "Bearer " + token.getToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sub").value("E0001"))
                .andExpect(jsonPath("$.employee_no").doesNotExist())
                .andExpect(jsonPath("$.email").doesNotExist())
                .andExpect(jsonPath("$.phone_number").doesNotExist());
    }

    @Test
    void userInfoReturns401WithoutBearerToken() throws Exception {
        userInfoMvc.perform(get("/oidc/userinfo"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("invalid_token"));
    }

    private String issueCode() {
        return protocolSupport.issueAuthorizationCode(
                "oauth2", "client", 1L, "/callback", "state", "session", "{}");
    }
}
