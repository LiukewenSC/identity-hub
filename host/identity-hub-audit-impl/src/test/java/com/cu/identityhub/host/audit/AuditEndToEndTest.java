package com.cu.identityhub.host.audit;

import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import com.cu.identityhub.core.id.SnowflakeIdGenerator;
import com.cu.identityhub.host.audit.internal.sanitize.AuditIdentifierDigest;
import com.cu.identityhub.mq.internal.MqConfiguration;
import com.cu.identityhub.test.support.MySqlTestSchema;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.ObjectMapper;

import javax.sql.DataSource;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 inmemory 消息 + 审计监听器 + MySQL 存储 + 查询服务的端到端闭环。
 *
 * @author kewen
 * @since 2026-12-14
 */
class AuditEndToEndTest {

    @Test
    void recordsDeliversToRepositoryAndQueriesEvent() {
        try (MySqlTestSchema schema = MySqlTestSchema.create()) {
            DataSource dataSource = schema.dataSource();
            new ApplicationContextRunner()
                    .withBean(DataSource.class, () -> dataSource)
                    .withBean(PlatformTransactionManager.class, () -> new DataSourceTransactionManager(dataSource))
                    .withBean(ObjectMapper.class, ObjectMapper::new)
                    .withBean(SnowflakeIdGenerator.class, () -> new SnowflakeIdGenerator(1, 1))
                    .withPropertyValues(
                            "identity-hub.mq.provider=inmemory",
                            "identity-hub.audit.repository=mysql",
                            "identity-hub.audit.dispatch.queue-capacity=16",
                            "identity-hub.audit.dispatch.drain-timeout=1s",
                            "mybatis-plus.global-config.banner=false")
                    .withConfiguration(AutoConfigurations.of(
                            MybatisPlusAutoConfiguration.class,
                            MqConfiguration.class,
                            AuditAutoConfiguration.class))
                    .run(context -> {
                        AuditRecorder recorder = context.getBean(AuditRecorder.class);
                        recorder.record(AuditEventCommand.builder()
                                .category(AuditCategory.AUTHN)
                                .action(AuditActions.AUTHN_LOGIN_COMPLETED)
                                .outcome(AuditOutcome.SUCCESS)
                                .actor(AuditActorType.USER, "42", "alice")
                                .target("USER", "42", "alice")
                                .loginStateId("LS_E2E_raw-login-state")
                                .traceId("TR_E2E_raw-trace")
                                .build());

                        JdbcClient jdbcClient = JdbcClient.create(dataSource);
                        awaitRow(jdbcClient);

                        // 存储值必须是摘要而非原文。
                        var stored = jdbcClient.sql(
                                        "SELECT login_state_id, trace_id FROM audit_event")
                                .query((rs, rowNum) -> new String[] {
                                        rs.getString(1), rs.getString(2) })
                                .single();
                        assertThat(stored[0])
                                .isEqualTo(AuditIdentifierDigest.digest("LS_E2E_raw-login-state"))
                                .hasSize(64)
                                .matches("[0-9a-f]{64}")
                                .isNotEqualTo("LS_E2E_raw-login-state");
                        assertThat(stored[1])
                                .isEqualTo(AuditIdentifierDigest.digest("TR_E2E_raw-trace"))
                                .hasSize(64)
                                .isNotEqualTo("TR_E2E_raw-trace");

                        // 调用方仍以原文精确查询，查询侧摘要后命中同一事件。
                        AuditQueryService queryService = context.getBean(AuditQueryService.class);
                        var page = queryService.findPage(AuditQuery.builder()
                                .categories(java.util.Set.of(AuditCategory.AUTHN))
                                .loginStateId("LS_E2E_raw-login-state")
                                .traceId("TR_E2E_raw-trace")
                                .page(1, 20)
                                .build());
                        assertThat(page.total()).isEqualTo(1);
                        assertThat(queryService.findPage(AuditQuery.builder()
                                .loginStateId("LS_E2E_raw-login-state")
                                .page(1, 20)
                                .build()).total()).isEqualTo(1);
                        assertThat(queryService.findPage(AuditQuery.builder()
                                .traceId("TR_E2E_raw-trace")
                                .page(1, 20)
                                .build()).total()).isEqualTo(1);

                        Object view = page.items().get(0);
                        assertThat(page.items().get(0).action()).isEqualTo(AuditActions.AUTHN_LOGIN_COMPLETED);
                        assertThat(page.items().get(0).actorId()).isEqualTo("42");
                        assertThat(page.items().get(0).loginStateId())
                                .isEqualTo(AuditIdentifierDigest.mask(stored[0]));
                        assertThat(page.items().get(0).traceId())
                                .isEqualTo(AuditIdentifierDigest.mask(stored[1]));
                        ObjectMapper mapper = context.getBean(ObjectMapper.class);
                        String serialized = mapper.writeValueAsString(view);
                        assertThat(serialized)
                                .doesNotContain("LS_E2E_raw-login-state")
                                .doesNotContain("TR_E2E_raw-trace")
                                .doesNotContain(stored[0])
                                .doesNotContain(stored[1])
                                .contains(AuditIdentifierDigest.mask(stored[0]));
                    });
        }
    }

    private void awaitRow(JdbcClient jdbcClient) throws InterruptedException {
        AtomicReference<Long> count = new AtomicReference<>(0L);
        Instant deadline = Instant.now().plus(Duration.ofSeconds(5));
        while (Instant.now().isBefore(deadline)) {
            count.set(jdbcClient.sql("SELECT COUNT(*) FROM audit_event").query(Long.class).single());
            if (count.get() > 0) {
                return;
            }
            Thread.sleep(50);
        }
        assertThat(count.get()).isPositive();
    }
}
