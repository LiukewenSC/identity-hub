package com.cu.identityhub.plugin.application.oidc;

import static org.assertj.core.api.Assertions.assertThat;

import com.cu.identityhub.plugin.application.core.host.ApplicationRegistry;
import com.cu.identityhub.plugin.application.core.host.ApplicationUserDirectory;
import com.cu.identityhub.plugin.application.core.model.ApplicationPluginInstanceView;
import com.cu.identityhub.plugin.application.core.model.ApplicationUserView;
import com.cu.identityhub.plugin.application.core.model.LogoutAction;
import com.cu.identityhub.plugin.application.core.model.LogoutSessionView;
import com.cu.identityhub.plugin.application.core.model.ParsedLogoutRequest;
import com.cu.identityhub.plugin.application.oauth2.support.OAuth2ApplicationConfigParser;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

/**
 * 验证 OIDC 登出校验的决策表：合法 hint 静默终止、过期可接受、未登记不跳转、归属不一致先确认。
 *
 * @author kewen
 * @since 2026-12-12
 */
class OidcLogoutServiceTest {

    /** issuer 与签发时保持一致。 */
    private static final String ISSUER = "http://localhost:9001";

    /** 被测签名服务。 */
    private OidcSigningKeyManager keyManager;

    /** 被测登出服务。 */
    private OidcLogoutService logoutService;

    /** 应用注册表替身。 */
    private ApplicationRegistry registry;

    /** 应用实例（登出回跳已登记 /bye）。 */
    private final ApplicationPluginInstanceView application = new ApplicationPluginInstanceView(
            "app_oidc", "client1", "oidc", "OIDC App",
            "{\"clientSecret\":\"s\",\"redirectUris\":[\"/cb\"],"
                    + "\"postLogoutRedirectUris\":[\"/bye\"],\"scopes\":[\"openid\"]}");

    @BeforeEach
    void setUp() {
        ObjectMapper objectMapper = new ObjectMapper();
        keyManager = new OidcSigningKeyManager(new InMemoryApplicationPluginStateService(), objectMapper);
        OidcApplicationConfigParser configParser = new OidcApplicationConfigParser(
                new OAuth2ApplicationConfigParser(objectMapper), objectMapper);
        ApplicationUserDirectory userDirectory = userId -> userId == 42L
                ? Optional.of(new ApplicationUserView(42L, "E0001", "admin", "Admin", null, null, "D01", List.of("D01")))
                : Optional.empty();
        logoutService = new OidcLogoutService(keyManager, configParser, userDirectory);
        registry = new ApplicationRegistry() {
            @Override
            public Optional<ApplicationPluginInstanceView> findByApplicationPluginInstanceId(String id) {
                return "app_oidc".equals(id) ? Optional.of(application) : Optional.empty();
            }

            @Override
            public Optional<ApplicationPluginInstanceView> findByApplicationPluginIdAndKey(String pluginId, String key) {
                return "oidc".equals(pluginId) && "client1".equals(key)
                        ? Optional.of(application)
                        : Optional.empty();
            }
        };
    }

    /** 签发一枚测试用 id_token。 */
    private String sign(String subject, String audience, long ttlSeconds) {
        return keyManager.signIdToken(ISSUER, subject, audience, "nonce-1", ttlSeconds, Map.of());
    }

    /** 当前会话视图：用户 42 / 会话 SS_1。 */
    private LogoutSessionView currentView(boolean confirmed) {
        return new LogoutSessionView(42L, "SS_1", ISSUER, "GET", confirmed);
    }

    @Test
    void validHintTerminatesSilentlyWithRegisteredRedirectAndState() {
        ParsedLogoutRequest result = logoutService.parse(registry, Map.of(
                "id_token_hint", sign("E0001", "client1", 300),
                "post_logout_redirect_uri", "/bye",
                "state", "s1"), currentView(false));

        assertThat(result.action()).isEqualTo(LogoutAction.TERMINATE);
        assertThat(result.redirectAfterLogout()).isNotNull();
        assertThat(result.redirectAfterLogout().action()).isEqualTo("/bye");
        assertThat(result.redirectAfterLogout().parameters())
                .extracting(p -> p.key() + "=" + p.value())
                .containsExactly("state=s1");
    }

    @Test
    void expiredHintStillTerminatesWhenSessionBelongsToSubject() {
        ParsedLogoutRequest result = logoutService.parse(registry, Map.of(
                "id_token_hint", sign("E0001", "client1", -3600)), currentView(false));

        assertThat(result.action()).isEqualTo(LogoutAction.TERMINATE);
        assertThat(result.redirectAfterLogout()).isNull();
    }

    @Test
    void unregisteredRedirectRequiresConfirmationAndNeverJumps() {
        ParsedLogoutRequest result = logoutService.parse(registry, Map.of(
                "id_token_hint", sign("E0001", "client1", 300),
                "post_logout_redirect_uri", "/evil"), currentView(false));

        assertThat(result.action()).isEqualTo(LogoutAction.REQUIRE_CONFIRMATION);
        assertThat(result.redirectAfterLogout()).isNull();
    }

    @Test
    void clientIdMismatchWithAudienceRequiresConfirmation() {
        ParsedLogoutRequest result = logoutService.parse(registry, Map.of(
                "id_token_hint", sign("E0001", "client1", 300),
                "client_id", "other"), currentView(false));

        assertThat(result.action()).isEqualTo(LogoutAction.REQUIRE_CONFIRMATION);
    }

    @Test
    void tamperedHintRequiresConfirmation() {
        String hint = sign("E0001", "client1", 300);
        String tampered = hint.substring(0, hint.length() - 2) + "AA";

        ParsedLogoutRequest result = logoutService.parse(registry, Map.of(
                "id_token_hint", tampered), currentView(false));

        assertThat(result.action()).isEqualTo(LogoutAction.REQUIRE_CONFIRMATION);
    }

    @Test
    void subjectMismatchRequiresConfirmationThenTerminatesAfterConfirm() {
        Map<String, String> parameters = Map.of(
                "id_token_hint", sign("E9999", "client1", 300),
                "post_logout_redirect_uri", "/bye");

        ParsedLogoutRequest beforeConfirm = logoutService.parse(registry, parameters, currentView(false));
        ParsedLogoutRequest afterConfirm = logoutService.parse(registry, parameters, currentView(true));

        assertThat(beforeConfirm.action()).isEqualTo(LogoutAction.REQUIRE_CONFIRMATION);
        assertThat(afterConfirm.action()).isEqualTo(LogoutAction.TERMINATE);
        assertThat(afterConfirm.redirectAfterLogout()).isNotNull();
        assertThat(afterConfirm.redirectAfterLogout().action()).isEqualTo("/bye");
    }

    @Test
    void noHintRequiresConfirmationThenConfirmedTerminatesWithRegisteredRedirect() {
        Map<String, String> parameters = Map.of(
                "client_id", "client1",
                "post_logout_redirect_uri", "/bye");

        ParsedLogoutRequest beforeConfirm = logoutService.parse(registry, parameters, currentView(false));
        ParsedLogoutRequest afterConfirm = logoutService.parse(registry, parameters, currentView(true));

        assertThat(beforeConfirm.action()).isEqualTo(LogoutAction.REQUIRE_CONFIRMATION);
        assertThat(afterConfirm.action()).isEqualTo(LogoutAction.TERMINATE);
        assertThat(afterConfirm.redirectAfterLogout()).isNotNull();
        assertThat(afterConfirm.redirectAfterLogout().action()).isEqualTo("/bye");
    }

    @Test
    void noCurrentSessionWithValidHintTerminatesIdempotently() {
        LogoutSessionView noSession = new LogoutSessionView(null, null, ISSUER, "GET", false);

        ParsedLogoutRequest result = logoutService.parse(registry, Map.of(
                "id_token_hint", sign("E0001", "client1", 300),
                "post_logout_redirect_uri", "/bye"), noSession);

        assertThat(result.action()).isEqualTo(LogoutAction.TERMINATE);
        assertThat(result.redirectAfterLogout()).isNotNull();
    }
}
