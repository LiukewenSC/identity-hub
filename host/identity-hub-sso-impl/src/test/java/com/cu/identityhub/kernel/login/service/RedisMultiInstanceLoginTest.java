package com.cu.identityhub.kernel.login.service;

import com.cu.identityhub.kernel.IdentityHubServerApp;
import com.cu.identityhub.kernel.TestAuthTraces;
import com.cu.identityhub.kernel.TestLoginStates;
import com.cu.identityhub.kernel.login.api.dto.FetchResultResp;
import com.cu.identityhub.kernel.login.domain.LoginStateContext;
import com.cu.identityhub.kernel.login.service.BeginAuthResult;
import com.cu.identityhub.kernel.login.service.LoginInitResult;
import com.cu.identityhub.kernel.login.service.LoginService;
import com.cu.identityhub.kernel.authentication.store.AuthTraceStore;
import com.cu.identityhub.kernel.login.store.LoginStateStore;
import com.cu.identityhub.test.support.MySqlTestSchema;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 本地 Redis 多实例登录测试：两个独立 Spring 上下文共享同一 Redis，
 * 验证 create/finish/fetch 可以跨实例完成。
 *
 * @author kewen
 * @since 2026-12-08
 */
@EnabledIf("localRedisAvailable")
class RedisMultiInstanceLoginTest {

    private static final MySqlTestSchema SCHEMA = MySqlTestSchema.create();

    @org.junit.jupiter.api.BeforeAll
    static void insertFixtureApplication() {
        TestLoginStates.insertFixtureApplication(
                org.springframework.jdbc.core.simple.JdbcClient.create(SCHEMA.dataSource()));
    }

    @AfterAll
    static void dropSchema() {
        SCHEMA.close();
    }

    static boolean localRedisAvailable() {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("localhost", 6379), 200);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    @Test
    void finishesAndFetchesLoginAcrossTwoInstances() throws Exception {
        String keyPrefix = "ih-multi-" + UUID.randomUUID();
        try (ConfigurableApplicationContext first = start(keyPrefix);
             ConfigurableApplicationContext second = start(keyPrefix)) {
            LoginService loginA = first.getBean(LoginService.class);
            LoginService loginB = second.getBean(LoginService.class);
            LoginStateStore stateStoreA = first.getBean(LoginStateStore.class);
            LoginStateStore stateStoreB = second.getBean(LoginStateStore.class);
            AuthTraceStore traceStoreA = first.getBean(AuthTraceStore.class);

            MockHttpServletResponse initResponse = new MockHttpServletResponse();
            LoginInitResult init = loginA.initLoginState(TestLoginStates.fixtureApplication(), TestLoginStates.fixtureAuthorizeRequest(),
                    new MockHttpServletRequest(), initResponse);
            LoginStateContext context = TestLoginStates.context(stateStoreA, init.getLoginStateId());
            loginA.listFirstAuthns(context);
            context = TestLoginStates.context(stateStoreA, init.getLoginStateId());
            BeginAuthResult begin = loginA.beginFirstAuth(context, "password", null);
            TestAuthTraces.markAuthenticated(traceStoreA, begin.getTraceId(),
                    "admin", 30001L, "Administrator", null);

            // 实例 B 从共享 Redis 读取同一登录态与轨迹，完成第一步认证并写入会话。
            LoginStateContext contextB = TestLoginStates.context(
                    stateStoreB, init.getLoginStateId());
            MockHttpServletResponse finishResponse = new MockHttpServletResponse();
            loginB.finishFirstAuth(contextB, begin.getTraceId(),
                    new MockHttpServletRequest(), finishResponse);
            Cookie sessionCookie = finishResponse.getCookie("idaas_login_session");
            assertThat(sessionCookie).isNotNull();

            // 实例 A 读取实例 B 写入的会话与登录态，完成 fetch。
            LoginStateContext finished = TestLoginStates.context(
                    stateStoreB, init.getLoginStateId());
            MockHttpServletRequest fetchRequest = new MockHttpServletRequest();
            fetchRequest.setCookies(new Cookie("idaas_login_session", sessionCookie.getValue()));
            FetchResultResp result = loginA.fetchResult(finished, fetchRequest,
                    new MockHttpServletResponse());

            assertThat(result).isNotNull();
            assertThat(TestLoginStates.state(stateStoreA, init.getLoginStateId()).getStage().name())
                    .isEqualTo("FINISHED");

            StringRedisTemplate template = first.getBean(StringRedisTemplate.class);
            Set<String> keys = template.keys(keyPrefix + ":*");
            if (keys != null && !keys.isEmpty()) {
                template.delete(keys);
            }
        }
    }

    private ConfigurableApplicationContext start(String keyPrefix) {
        return new SpringApplicationBuilder(IdentityHubServerApp.class)
                .web(WebApplicationType.NONE)
                .run("--spring.datasource.url=" + SCHEMA.jdbcUrl(),
                        "--spring.datasource.username=" + SCHEMA.username(),
                        "--spring.datasource.password=" + SCHEMA.password(),
                        "--spring.sql.init.mode=always",
                        "--spring.datasource.hikari.maximum-pool-size=1",
                        "--identity-hub.cache.provider=redis",
                        "--identity-hub.cache.key-prefix=" + keyPrefix,
                        "--spring.data.redis.host=localhost",
                        "--spring.data.redis.port=6379",
                        "--spring.main.banner-mode=off",
                        "--logging.level.root=WARN");
    }
}
