package com.cu.identityhub.plugin.application.oauth2;

import com.cu.identityhub.plugin.application.oauth2.support.OAuth2ProtocolSupport;
import com.cu.identityhub.core.cache.MapCache;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证授权码一次性消费、过期、并发消费与 access token 插件隔离。
 *
 * @author kewen
 * @since 2026-12-07
 */
class OAuth2ProtocolSupportTest {

    @Test
    void consumesAuthorizationCodeOnlyOnce() {
        OAuth2ProtocolSupport support = support(300, 3600);
        String code = support.issueAuthorizationCode("oauth2", "client", 1L, "/callback",
                "state", "session", "{\"scope\":\"openid\"}");

        assertThat(support.consumeAuthorizationCode(code, "oauth2")).isPresent();
        assertThat(support.consumeAuthorizationCode(code, "oauth2")).isEmpty();
    }

    @Test
    void authorizationCodeIsIsolatedByApplicationPlugin() {
        OAuth2ProtocolSupport support = support(300, 3600);
        String code = support.issueAuthorizationCode("oauth2", "client", 1L, "/callback",
                "state", "session", "{}");

        assertThat(support.findAuthorizationCode(code, "oauth2")).isPresent();
        assertThat(support.findAuthorizationCode(code, "oidc")).isEmpty();
        assertThat(support.consumeAuthorizationCode(code, "oidc")).isEmpty();
        assertThat(support.findAuthorizationCode(code, "oauth2")).isPresent();
    }

    @Test
    void rejectsExpiredAuthorizationCode() {
        OAuth2ProtocolSupport support = support(-1, 3600);
        String code = support.issueAuthorizationCode("oauth2", "client", 1L, "/callback",
                "state", "session", "{}");

        assertThat(support.consumeAuthorizationCode(code, "oauth2")).isEmpty();
    }

    @Test
    void concurrentConsumersOnlyOneWins() throws Exception {
        OAuth2ProtocolSupport support = support(300, 3600);
        String code = support.issueAuthorizationCode("oauth2", "client", 1L, "/callback",
                "state", "session", "{}");

        try (ExecutorService executor = Executors.newFixedThreadPool(8)) {
            List<Callable<Boolean>> tasks = new ArrayList<>();
            for (int i = 0; i < 16; i++) {
                tasks.add(() -> support.consumeAuthorizationCode(code, "oauth2").isPresent());
            }
            List<Future<Boolean>> results = executor.invokeAll(tasks);
            long winners = 0;
            for (Future<Boolean> result : results) {
                if (result.get()) {
                    winners++;
                }
            }
            assertThat(winners).isEqualTo(1);
        }
    }

    @Test
    void findsAccessTokenOnlyForItsPlugin() {
        OAuth2ProtocolSupport support = support(300, 3600);
        var token = support.issueAccessToken("oauth2", "client", 1L, "openid");

        assertThat(support.findValidAccessToken(token.getToken(), "oauth2")).isPresent();
        assertThat(support.findValidAccessToken(token.getToken(), "oidc")).isEmpty();
    }

    @Test
    void rejectsExpiredAccessToken() {
        OAuth2ProtocolSupport support = support(300, -1);
        var token = support.issueAccessToken("oauth2", "client", 1L, "openid");

        assertThat(support.findValidAccessToken(token.getToken(), "oauth2")).isEmpty();
    }

    private OAuth2ProtocolSupport support(int codeTtl, int tokenTtl) {
        return new OAuth2ProtocolSupport(new MapCache(), codeTtl, tokenTtl);
    }
}
