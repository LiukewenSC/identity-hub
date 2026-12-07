package com.cu.sso.application.oauth2;

import com.cu.sso.application.oauth2.support.OAuth2ProtocolSupport;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证授权码一次性消费、过期与 access token 插件隔离。
 */
class OAuth2ProtocolSupportTest {

    @TempDir
    Path tempDir;

    @Test
    void consumesAuthorizationCodeOnlyOnce() throws Exception {
        OAuth2ProtocolSupport support = support(300, 3600);
        String code = support.issueAuthorizationCode("oauth2", "client", "user", "/callback",
                "state", "session", "{\"scope\":\"openid\"}");

        assertThat(support.consumeAuthorizationCode(code)).isPresent();
        assertThat(support.consumeAuthorizationCode(code)).isEmpty();
    }

    @Test
    void rejectsExpiredAuthorizationCode() throws Exception {
        OAuth2ProtocolSupport support = support(-1, 3600);
        String code = support.issueAuthorizationCode("oauth2", "client", "user", "/callback",
                "state", "session", "{}");

        assertThat(support.consumeAuthorizationCode(code)).isEmpty();
    }

    @Test
    void findsAccessTokenOnlyForItsPlugin() throws Exception {
        OAuth2ProtocolSupport support = support(300, 3600);
        var token = support.issueAccessToken("oauth2", "client", "user", "openid");

        assertThat(support.findValidAccessToken(token.getToken(), "oauth2")).isPresent();
        assertThat(support.findValidAccessToken(token.getToken(), "oidc")).isEmpty();
    }

    @Test
    void rejectsExpiredAccessToken() throws Exception {
        OAuth2ProtocolSupport support = support(300, -1);
        var token = support.issueAccessToken("oauth2", "client", "user", "openid");

        assertThat(support.findValidAccessToken(token.getToken(), "oauth2")).isEmpty();
    }

    @Test
    void authorizationCodeRollsBackWithHostTransaction() throws Exception {
        Path database = Files.createTempFile(tempDir, "oauth2-rollback", ".db");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:sqlite:" + database.toAbsolutePath());
        OAuth2ProtocolSupport support = new OAuth2ProtocolSupport(dataSource, 300, 3600);
        TransactionTemplate transactionTemplate = new TransactionTemplate(
                new DataSourceTransactionManager(dataSource));

        assertThatThrownBy(() -> transactionTemplate.execute(status -> {
            support.issueAuthorizationCode("oauth2", "client", "user", "/callback",
                    "state", "session", "{}");
            throw new IllegalStateException("host update failed");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(JdbcClient.create(dataSource)
                .sql("SELECT COUNT(*) FROM application_authorization_code")
                .query(Integer.class)
                .single()).isZero();
    }

    private OAuth2ProtocolSupport support(int codeTtl, int tokenTtl) throws Exception {
        Path database = Files.createTempFile(tempDir, "oauth2-support", ".db");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:sqlite:" + database.toAbsolutePath());
        return new OAuth2ProtocolSupport(dataSource, codeTtl, tokenTtl);
    }
}
