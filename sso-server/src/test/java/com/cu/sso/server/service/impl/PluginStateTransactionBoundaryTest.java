package com.cu.sso.server.service.impl;

import com.cu.sso.plugin.core.RedirectAuthenticationPlugin;
import com.cu.sso.plugin.core.model.AuthResult;
import com.cu.sso.plugin.core.model.AuthTraceView;
import com.cu.sso.plugin.core.model.RedirectCallbackRequest;
import com.cu.sso.plugin.oidc.OidcAuthContext;
import com.cu.sso.plugin.oidc.OidcAuthContextRepository;
import com.cu.sso.server.exception.BusinessException;
import com.cu.sso.server.model.AuthTrace;
import com.cu.sso.server.model.AuthenticationPluginInstance;
import com.cu.sso.server.model.TraceStatus;
import com.cu.sso.server.repository.AuthTraceRepository;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.when;

/**
 * 验证插件私有状态的写入被宿主事务覆盖：插件在自己的表里消费协议上下文，
 * 宿主随后的轨迹回填失败时，这次消费必须一并回滚。
 * 这是"插件不感知事务"这一设计前提的直接证据。
 *
 * @author kewen
 * @since 2026-12-06
 */
@SpringBootTest
class PluginStateTransactionBoundaryTest {

    private static final Path DATABASE;

    static {
        try {
            DATABASE = Files.createTempFile("plugin-state-tx", ".db");
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",
                () -> "jdbc:sqlite:" + DATABASE.toAbsolutePath() + "?foreign_keys=true");
        registry.add("spring.sql.init.mode", () -> "always");
    }

    @Autowired
    AuthenticationCompletionService completionService;
    @Autowired
    OidcAuthContextRepository contextRepository;
    @Autowired
    JdbcClient jdbcClient;

    /** 轨迹仓储用 mock 替代，便于让宿主侧回填恰好失败并观察回滚。 */
    @MockitoBean
    AuthTraceRepository authTraceRepository;

    @Test
    void pluginStateWriteRollsWithHostTransaction() {
        seedTrace("trace-rollback");
        contextRepository.save(context("trace-rollback", "state-rollback"));
        when(authTraceRepository.findById("trace-rollback"))
                .thenReturn(Optional.of(pendingTrace("trace-rollback")));
        // 宿主侧回填返回 0 表示认证未被记录，服务必须抛错并让事务整体回滚。
        when(authTraceRepository.updateAuthResult(any(), any(), anyLong(), any(), any(), anyBoolean()))
                .thenReturn(0);
        ConsumingPlugin plugin = new ConsumingPlugin();

        assertThatThrownBy(() -> completionService.completeRedirect(plugin,
                auth("trace-rollback"), Map.of("state", "state-rollback"),
                Map.of("oidc_state", "state-rollback")))
                .isInstanceOf(BusinessException.class);
        // 前置断言：插件确实消费过上下文，否则"仍然存在"只是空跑。
        assertThat(plugin.evaluations).isEqualTo(1);

        // 插件已在同一事务里删掉上下文；宿主回填失败后必须重新可见。
        assertThat(contextRepository.findByState("state-rollback")).isPresent();
    }

    @Test
    void replayedCallbackIsRejectedAfterContextConsumed() {
        seedTrace("trace-replay");
        contextRepository.save(context("trace-replay", "state-replay"));
        when(authTraceRepository.updateAuthResult(any(), any(), anyLong(), any(), any(), anyBoolean()))
                .thenReturn(1);
        when(authTraceRepository.findById("trace-replay"))
                .thenReturn(Optional.of(pendingTrace("trace-replay")));

        ConsumingPlugin plugin = new ConsumingPlugin();
        AuthResult first = completionService.completeRedirect(plugin, auth("trace-replay"),
                Map.of("state", "state-replay"), Map.of("oidc_state", "state-replay"));
        assertThat(first.isSuccess()).isTrue();

        // 上下文已被一次性消费，重放的回调在解析阶段就应被拒绝，不进入协议求值。
        assertThatThrownBy(() -> completionService.completeRedirect(plugin, auth("trace-replay"),
                Map.of("state", "state-replay"), Map.of("oidc_state", "state-replay")))
                .isInstanceOf(BusinessException.class);
        assertThat(plugin.evaluations).isEqualTo(1);
    }

    /** 模拟真实协议插件：在自己的私有表里一次性消费协议上下文。 */
    private final class ConsumingPlugin implements RedirectAuthenticationPlugin {

        private int evaluations;

        @Override
        public String authenticationPluginId() {
            return "system_plugin_oidc";
        }

        @Override
        public String displayName() {
            return "Consuming Stub";
        }

        @Override
        public String buildAuthUrl(com.cu.sso.plugin.core.model.AuthenticationPluginInstanceView instanceView, String traceId,
                                   String redirectUri) {
            return "/stub?traceId=" + traceId;
        }

        @Override
        public Optional<String> resolveTraceId(RedirectCallbackRequest request) {
            return contextRepository.findByState(request.getParameters().get("state"))
                    .map(OidcAuthContext::getTraceId);
        }

        @Override
        public AuthResult evaluateCallback(RedirectCallbackRequest request, AuthTraceView trace) {
            evaluations++;
            if (contextRepository.consumeByState(request.getParameters().get("state")) != 1) {
                throw new IllegalStateException("context already consumed");
            }
            return AuthResult.success("admin", 1L, "E0001", "Administrator");
        }

        @Override
        public String callbackCookieName() {
            return "oidc_state";
        }
    }

    private void seedTrace(String traceId) {
        jdbcClient.sql("""
                INSERT OR REPLACE INTO auth_trace
                    (trace_id, authentication_plugin_id, authentication_plugin_instance_uuid, authentication_plugin_instance_id,
                     login_state_id, status, created_at, expires_at)
                VALUES
                    (:traceId, 'system_plugin_oidc', 'auth_uuid_oidc', 'oidc',
                     'login-1', 'PENDING', 1, 4102444800)
                """).param("traceId", traceId).update();
    }

    private AuthTrace pendingTrace(String traceId) {
        AuthTrace trace = new AuthTrace();
        trace.setTraceId(traceId);
        trace.setAuthenticationPluginId("system_plugin_oidc");
        trace.setAuthenticationPluginInstanceId("oidc");
        trace.setAuthenticationPluginInstanceUuid("auth_uuid_oidc");
        trace.setLoginStateId("login-1");
        trace.setStatus(TraceStatus.PENDING);
        trace.setCreatedAt(1L);
        trace.setExpiresAt(Instant.now().getEpochSecond() + 600);
        return trace;
    }

    private OidcAuthContext context(String traceId, String state) {
        OidcAuthContext context = new OidcAuthContext();
        context.setTraceId(traceId);
        context.setState(state);
        context.setNonce("nonce-" + state);
        context.setCodeVerifier("verifier-" + state);
        long now = Instant.now().getEpochSecond();
        context.setCreatedAt(now);
        context.setExpiresAt(now + 600);
        return context;
    }

    private AuthenticationPluginInstance auth(String traceId) {
        AuthenticationPluginInstance auth = new AuthenticationPluginInstance();
        auth.setAuthenticationPluginInstanceId("oidc");
        auth.setAuthenticationPluginInstanceUuid("auth_uuid_oidc");
        auth.setAuthenticationPluginId("system_plugin_oidc");
        auth.setEnabled(true);
        return auth;
    }
}
