package com.cu.sso.server.application;

import com.cu.sso.server.application.service.ApplicationAuthorizationService;

import com.cu.sso.application.oauth2.support.OAuth2EndpointException;
import com.cu.sso.application.oauth2.support.OAuth2TokenEndpointService;
import com.cu.sso.application.oauth2.support.OAuth2UserInfoService;
import com.cu.sso.application.oidc.OidcTokenService;
import com.cu.sso.server.login.service.FetchResultResponse;
import com.cu.sso.server.TestAuthTraces;
import com.cu.sso.server.TestLoginStates;
import com.cu.sso.server.login.domain.LoginStage;
import com.cu.sso.server.login.domain.LoginStateContext;
import com.cu.sso.server.login.service.BeginAuthResult;
import com.cu.sso.server.login.service.LoginInitResult;
import com.cu.sso.server.login.service.LoginService;
import com.cu.sso.server.authentication.store.AuthTraceStore;
import com.cu.sso.server.login.store.LoginStateStore;
import jakarta.servlet.http.Cookie;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import com.cu.sso.test.support.MySqlTestSchema;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 应用插件全链路集成测试：通用授权入口 → 登录态 → fetch_result → CSRD → token → userinfo。
 */
@SpringBootTest
class ApplicationPluginIntegrationTest {

    private static final MySqlTestSchema SCHEMA = MySqlTestSchema.create();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", SCHEMA::jdbcUrl);
        registry.add("spring.datasource.username", SCHEMA::username);
        registry.add("spring.datasource.password", SCHEMA::password);
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "1");
        registry.add("spring.sql.init.mode", () -> "always");
    }

    @AfterAll
    static void dropSchema() {
        SCHEMA.close();
    }

    @Autowired
    ApplicationAuthorizationService authorizationService;
    @Autowired
    LoginService loginService;
    @Autowired
    LoginStateStore loginStateStore;
    @Autowired
    AuthTraceStore authTraceStore;
    @Autowired
    OAuth2TokenEndpointService tokenEndpointService;
    @Autowired
    OAuth2UserInfoService userInfoService;
    @Autowired
    OidcTokenService oidcTokenService;

    @Test
    void completesOAuth2ApplicationFlowEndToEnd() throws Exception {
        MockHttpServletRequest authorizeRequest = new MockHttpServletRequest("GET", "/application/oauth2/authorize");
        authorizeRequest.setServerName("localhost");
        authorizeRequest.setServerPort(9001);
        authorizeRequest.addParameter("client_id", "demo_app");
        authorizeRequest.addParameter("redirect_uri", "/sp/callback");
        authorizeRequest.addParameter("response_type", "code");
        authorizeRequest.addParameter("state", "test-state");
        authorizeRequest.addParameter("scope", "openid");
        MockHttpServletResponse authorizeResponse = new MockHttpServletResponse();

        authorizationService.authorize("oauth2", authorizeRequest, authorizeResponse);

        String redirect = authorizeResponse.getRedirectedUrl();
        assertThat(redirect).contains("/frontend/login/#/login?loginStateId=LS_");
        String loginStateId = redirect.substring(redirect.indexOf("loginStateId=") + "loginStateId=".length());

        Cookie bindingCookie = cookie(authorizeResponse, "idaas_login_flow");
        assertThat(bindingCookie).isNotNull();
        LoginStateContext context = TestLoginStates.context(loginStateStore, loginStateId);

        MockHttpServletRequest loginRequest = new MockHttpServletRequest("GET", "/api/open/v2.0/public/login/list_first_authns");
        loginRequest.setCookies(bindingCookie);
        loginService.listFirstAuthns(context);
        context = TestLoginStates.context(loginStateStore, loginStateId);

        BeginAuthResult begin = loginService.beginFirstAuth(context, "password", null);
        TestAuthTraces.markAuthenticated(
                authTraceStore, begin.getTraceId(), "admin", 30001L, "Administrator", null);

        MockHttpServletResponse finishResponse = new MockHttpServletResponse();
        loginService.finishFirstAuth(context, begin.getTraceId(), loginRequest, finishResponse);
        assertThat(TestLoginStates.state(loginStateStore, loginStateId).getStage())
                .isEqualTo(LoginStage.LOGIN_COMPLETE);

        FetchResultResponse fetch = loginService.fetchResult(
                TestLoginStates.context(loginStateStore, loginStateId),
                new MockHttpServletRequest(), new MockHttpServletResponse());
        assertThat(fetch.getCrossSiteRedirectDirective().getAction()).isEqualTo("/sp/callback");
        String code = fetch.getCrossSiteRedirectDirective().getParameters().stream()
                .filter(parameter -> "code".equals(parameter.getKey()))
                .findFirst().orElseThrow().getValue();

        Map<String, String> tokenParams = new HashMap<>();
        tokenParams.put("grant_type", "authorization_code");
        tokenParams.put("code", code);
        tokenParams.put("client_id", "demo_app");
        tokenParams.put("client_secret", "demo_secret");
        tokenParams.put("redirect_uri", "/sp/callback");
        var token = tokenEndpointService.exchange("oauth2", tokenParams, null);

        Map<String, Object> claims = userInfoService.userInfo(
                "oauth2", "Bearer " + token.accessToken().getToken());
        assertThat(claims.get("sub")).isEqualTo("E0001");
        assertThat(claims.get("employee_no")).isEqualTo("E0001");
        assertThat(claims.get("dept_code")).isEqualTo("ROOT");
        assertThat(claims.get("preferred_username")).isEqualTo("admin");
        assertThat(claims.get("email")).isEqualTo("admin@example.com");

        assertThatThrownBy(() -> tokenEndpointService.exchange("oauth2", tokenParams, null))
                .isInstanceOf(OAuth2EndpointException.class)
                .hasMessageContaining("Invalid or expired authorization code");
    }

    @Test
    void completesOidcApplicationFlowEndToEnd() throws Exception {
        String redirectUri = "http://localhost:8080/login/oauth2/code/identity-hub-oidc";
        MockHttpServletRequest authorizeRequest = new MockHttpServletRequest("GET", "/application/oidc/authorize");
        authorizeRequest.setServerName("localhost");
        authorizeRequest.setServerPort(9002);
        authorizeRequest.addParameter("client_id", "identity-hub-oidc-demo");
        authorizeRequest.addParameter("redirect_uri", redirectUri);
        authorizeRequest.addParameter("response_type", "code");
        authorizeRequest.addParameter("state", "oidc-state");
        authorizeRequest.addParameter("scope", "openid profile email");
        authorizeRequest.addParameter("nonce", "oidc-nonce");
        MockHttpServletResponse authorizeResponse = new MockHttpServletResponse();

        authorizationService.authorize("oidc", authorizeRequest, authorizeResponse);

        String redirect = authorizeResponse.getRedirectedUrl();
        assertThat(redirect).contains("/frontend/login/#/login?loginStateId=LS_");
        String loginStateId = redirect.substring(redirect.indexOf("loginStateId=") + "loginStateId=".length());

        Cookie bindingCookie = cookie(authorizeResponse, "idaas_login_flow");
        assertThat(bindingCookie).isNotNull();
        LoginStateContext context = TestLoginStates.context(loginStateStore, loginStateId);

        MockHttpServletRequest loginRequest = new MockHttpServletRequest("GET", "/api/open/v2.0/public/login/list_first_authns");
        loginRequest.setCookies(bindingCookie);
        loginService.listFirstAuthns(context);
        context = TestLoginStates.context(loginStateStore, loginStateId);

        BeginAuthResult begin = loginService.beginFirstAuth(context, "password", null);
        TestAuthTraces.markAuthenticated(
                authTraceStore, begin.getTraceId(), "admin", 30001L, "Administrator", null);

        MockHttpServletResponse finishResponse = new MockHttpServletResponse();
        loginService.finishFirstAuth(context, begin.getTraceId(), loginRequest, finishResponse);
        assertThat(TestLoginStates.state(loginStateStore, loginStateId).getStage())
                .isEqualTo(LoginStage.LOGIN_COMPLETE);

        FetchResultResponse fetch = loginService.fetchResult(
                TestLoginStates.context(loginStateStore, loginStateId),
                new MockHttpServletRequest(), new MockHttpServletResponse());
        assertThat(fetch.getCrossSiteRedirectDirective().getAction()).isEqualTo(redirectUri);
        String code = fetch.getCrossSiteRedirectDirective().getParameters().stream()
                .filter(parameter -> "code".equals(parameter.getKey()))
                .findFirst().orElseThrow().getValue();

        // OAuth2 token 端点不能读取或消费 OIDC 插件签发的授权码。
        Map<String, String> crossPluginParams = new HashMap<>();
        crossPluginParams.put("grant_type", "authorization_code");
        crossPluginParams.put("code", code);
        crossPluginParams.put("client_id", "demo_app");
        crossPluginParams.put("client_secret", "demo_secret");
        crossPluginParams.put("redirect_uri", "/sp/callback");
        assertThatThrownBy(() -> tokenEndpointService.exchange("oauth2", crossPluginParams, null))
                .isInstanceOf(OAuth2EndpointException.class)
                .hasMessageContaining("Invalid or expired authorization code");

        Map<String, String> tokenParams = new HashMap<>();
        tokenParams.put("grant_type", "authorization_code");
        tokenParams.put("code", code);
        tokenParams.put("client_id", "identity-hub-oidc-demo");
        tokenParams.put("client_secret", "identity-hub-oidc-secret");
        tokenParams.put("redirect_uri", redirectUri);
        var token = oidcTokenService.exchange("oidc", tokenParams, null, "http://localhost:9001");

        assertThat(token.accessToken()).isNotBlank();
        assertThat(token.idToken()).isNotBlank();

        Map<String, Object> claims = userInfoService.userInfo(
                "oidc", "Bearer " + token.accessToken());
        assertThat(claims.get("sub")).isEqualTo("E0001");
        assertThat(claims.get("employee_no")).isEqualTo("E0001");
        assertThat(claims.get("dept_code")).isEqualTo("ROOT");
        assertThat(claims.get("preferred_username")).isEqualTo("admin");
    }

    private Cookie cookie(MockHttpServletResponse response, String name) {
        for (Cookie cookie : response.getCookies()) {
            if (name.equals(cookie.getName())) {
                return cookie;
            }
        }
        return null;
    }
}
