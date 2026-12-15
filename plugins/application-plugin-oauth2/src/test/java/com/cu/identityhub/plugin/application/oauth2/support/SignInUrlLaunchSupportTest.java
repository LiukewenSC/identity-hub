package com.cu.identityhub.plugin.application.oauth2.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

/**
 * 验证门户启动目标解析：只接受合法的绝对 http/https 登记值，
 * 其余配置问题一律收敛为不支持启动且不抛异常。
 *
 * @author kewen
 * @since 2026-12-15
 */
class SignInUrlLaunchSupportTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void validAbsoluteSignInUrlIsReturnedAsRegistered() {
        assertThat(SignInUrlLaunchSupport.resolveLaunchUrl(
                application("{\"signInUrl\":\"http://localhost:8081/oauth2/authorization/identity-hub-oidc\"}"),
                objectMapper))
                .contains("http://localhost:8081/oauth2/authorization/identity-hub-oidc");
        assertThat(SignInUrlLaunchSupport.resolveLaunchUrl(
                application("{\"signInUrl\":\"  https://sp.example.com/login  \"}"), objectMapper))
                .contains("https://sp.example.com/login");
    }

    @Test
    void missingOrNonStringSignInUrlIsUnsupported() {
        assertThat(SignInUrlLaunchSupport.resolveLaunchUrl(application("{}"), objectMapper)).isEmpty();
        assertThat(SignInUrlLaunchSupport.resolveLaunchUrl(
                application("{\"signInUrl\":123}"), objectMapper)).isEmpty();
        assertThat(SignInUrlLaunchSupport.resolveLaunchUrl(
                application("{\"signInUrl\":\"  \"}"), objectMapper)).isEmpty();
    }

    @Test
    void relativeOrNonHttpSignInUrlIsUnsupported() {
        assertThat(SignInUrlLaunchSupport.resolveLaunchUrl(
                application("{\"signInUrl\":\"/oauth2/authorization/app\"}"), objectMapper)).isEmpty();
        assertThat(SignInUrlLaunchSupport.resolveLaunchUrl(
                application("{\"signInUrl\":\"javascript:alert(1)\"}"), objectMapper)).isEmpty();
        assertThat(SignInUrlLaunchSupport.resolveLaunchUrl(
                application("{\"signInUrl\":\"ftp://sp.example.com/login\"}"), objectMapper)).isEmpty();
    }

    @Test
    void signInUrlWithUserInfoIsUnsupported() {
        assertThat(SignInUrlLaunchSupport.resolveLaunchUrl(
                application("{\"signInUrl\":\"https://user:pass@sp.example.com/login\"}"), objectMapper))
                .isEmpty();
    }

    @Test
    void malformedAttributesAreUnsupportedWithoutThrowing() {
        assertThat(SignInUrlLaunchSupport.resolveLaunchUrl(application("not-json"), objectMapper)).isEmpty();
        assertThat(SignInUrlLaunchSupport.resolveLaunchUrl(application(null), objectMapper)).isEmpty();
    }

    @Test
    void configParserCarriesRegisteredSignInUrlWithoutRejectingIt() {
        OAuth2ApplicationConfigParser parser = new OAuth2ApplicationConfigParser(objectMapper);
        String withSignIn = "{\"clientSecret\":\"s\",\"redirectUris\":[\"http://localhost:8081/cb\"],"
                + "\"signInUrl\":\"http://localhost:8081/oauth2/authorization/app\"}";

        assertThat(parser.parse(application(withSignIn)).getSignInUrl())
                .isEqualTo("http://localhost:8081/oauth2/authorization/app");
        assertThat(parser.parse(application("{\"clientSecret\":\"s\"}")).getSignInUrl()).isNull();
    }

    private ApplicationPluginInstanceView application(String attributes) {
        return new ApplicationPluginInstanceView("corp-app", "corp-app", "oauth2", "企业应用", attributes);
    }
}
