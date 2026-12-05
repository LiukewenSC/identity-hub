package com.example.logindemo.service.impl;

import com.example.logindemo.model.LoginState;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证登录态与 HttpOnly 浏览器 Cookie 的服务端绑定。
 *
 * @author kewen
 * @since 2026-12-05
 */
class LoginStateBindingServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void bindsLoginStateToHttpOnlyBrowserCookie() throws Exception {
        Path database = Files.createTempFile(tempDir, "login-binding", ".db");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:sqlite:" + database.toAbsolutePath());
        new ResourceDatabasePopulator(new ClassPathResource("db/schema.sql")).execute(dataSource);
        JdbcClient jdbcClient = JdbcClient.create(dataSource);
        long now = Instant.now().getEpochSecond();
        jdbcClient.sql("""
                INSERT INTO login_state (login_state_id, stage, created_at, expires_at)
                VALUES ('LS_1', 'WAIT_STEP1_AUTHN', :now, :expiresAt)
                """).param("now", now).param("expiresAt", now + 3600).update();
        LoginState loginState = new LoginState();
        loginState.setLoginStateId("LS_1");
        loginState.setExpiresAt(now + 3600);
        LoginStateBindingService service = new LoginStateBindingService(jdbcClient);
        MockHttpServletResponse response = new MockHttpServletResponse();

        service.bind(loginState, response);

        var cookie = response.getCookie("idaas_login_flow");
        assertThat(cookie).isNotNull();
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.getPath()).isEqualTo("/");
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(cookie);
        assertThat(service.verify(loginState, request)).isTrue();

        MockHttpServletRequest otherBrowser = new MockHttpServletRequest();
        otherBrowser.setCookies(new jakarta.servlet.http.Cookie("idaas_login_flow", "other-token"));
        assertThat(service.verify(loginState, otherBrowser)).isFalse();
    }
}
