package com.cu.identityhub.host.audit;

import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import com.cu.identityhub.core.id.SnowflakeIdGenerator;
import com.cu.identityhub.core.mq.MessagePublisher;
import com.cu.identityhub.core.mq.OutboundMessage;
import com.cu.identityhub.core.mq.PublishReceipt;
import com.cu.identityhub.host.audit.internal.web.AuditWebInterceptor;
import com.cu.identityhub.host.audit.internal.consume.AuditEventListener;
import com.cu.identityhub.host.audit.internal.retention.AuditRetentionCleaner;
import com.cu.identityhub.test.support.MySqlTestSchema;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.ObjectMapper;

import javax.sql.DataSource;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证审计自动装配、MySQL 存储选择与未实现 provider 的启动失败。
 *
 * @author kewen
 * @since 2026-12-14
 */
class AuditAutoConfigurationTest {

    @Test
    void createsAuditBeansWithMysqlRepository() {
        try (MySqlTestSchema schema = MySqlTestSchema.create()) {
            DataSource dataSource = schema.dataSource();
            new ApplicationContextRunner()
                    .withBean(DataSource.class, () -> dataSource)
                    .withBean(PlatformTransactionManager.class, () -> new DataSourceTransactionManager(dataSource))
                    .withBean(ObjectMapper.class, ObjectMapper::new)
                    .withBean(SnowflakeIdGenerator.class, () -> new SnowflakeIdGenerator(1, 1))
                    .withBean(MessagePublisher.class, RecordingPublisher::new)
                    .withPropertyValues(
                            "identity-hub.audit.repository=mysql",
                            "mybatis-plus.global-config.banner=false")
                    .withConfiguration(AutoConfigurations.of(
                            MybatisPlusAutoConfiguration.class,
                            AuditAutoConfiguration.class))
                    .run(context -> {
                        assertThat(context).hasSingleBean(AuditRecorder.class);
                        assertThat(context).hasSingleBean(AuditQueryService.class);
                        assertThat(context).hasSingleBean(AuditEventListener.class);
                        assertThat(context).hasSingleBean(AuditRetentionCleaner.class);
                        assertThat(context).hasSingleBean(AuditWebInterceptor.class);
                    });
        }
    }

    @Test
    void rejectsUnimplementedProviderAtStartup() {
        try (MySqlTestSchema schema = MySqlTestSchema.create()) {
            DataSource dataSource = schema.dataSource();
            new ApplicationContextRunner()
                    .withBean(DataSource.class, () -> dataSource)
                    .withBean(PlatformTransactionManager.class, () -> new DataSourceTransactionManager(dataSource))
                    .withBean(ObjectMapper.class, ObjectMapper::new)
                    .withBean(SnowflakeIdGenerator.class, () -> new SnowflakeIdGenerator(1, 1))
                    .withBean(MessagePublisher.class, RecordingPublisher::new)
                    .withPropertyValues(
                            "identity-hub.audit.repository=sls",
                            "mybatis-plus.global-config.banner=false")
                    .withConfiguration(AutoConfigurations.of(
                            MybatisPlusAutoConfiguration.class,
                            AuditAutoConfiguration.class))
                    .run(context -> {
                        assertThat(context).hasFailed();
                        Throwable rootCause = context.getStartupFailure();
                        while (rootCause.getCause() != null) {
                            rootCause = rootCause.getCause();
                        }
                        assertThat(rootCause.getMessage())
                                .contains("No audit repository implementation configured for provider: SLS");
                    });
        }
    }

    @Test
    void rejectsElasticsearchWithoutUrisAtStartup() {
        try (MySqlTestSchema schema = MySqlTestSchema.create()) {
            DataSource dataSource = schema.dataSource();
            new ApplicationContextRunner()
                    .withBean(DataSource.class, () -> dataSource)
                    .withBean(PlatformTransactionManager.class, () -> new DataSourceTransactionManager(dataSource))
                    .withBean(ObjectMapper.class, ObjectMapper::new)
                    .withBean(SnowflakeIdGenerator.class, () -> new SnowflakeIdGenerator(1, 1))
                    .withBean(MessagePublisher.class, RecordingPublisher::new)
                    .withPropertyValues(
                            "identity-hub.audit.repository=elasticsearch",
                            "mybatis-plus.global-config.banner=false")
                    .withConfiguration(AutoConfigurations.of(
                            MybatisPlusAutoConfiguration.class,
                            AuditAutoConfiguration.class))
                    .run(context -> {
                        assertThat(context).hasFailed();
                        Throwable rootCause = context.getStartupFailure();
                        while (rootCause.getCause() != null) {
                            rootCause = rootCause.getCause();
                        }
                        assertThat(rootCause.getMessage())
                                .contains("elasticsearchConfigValid");
                    });
        }
    }

    @Test
    void mysqlModeIgnoresInvalidElasticsearchSegment() {
        try (MySqlTestSchema schema = MySqlTestSchema.create()) {
            DataSource dataSource = schema.dataSource();
            new ApplicationContextRunner()
                    .withBean(DataSource.class, () -> dataSource)
                    .withBean(PlatformTransactionManager.class, () -> new DataSourceTransactionManager(dataSource))
                    .withBean(ObjectMapper.class, ObjectMapper::new)
                    .withBean(SnowflakeIdGenerator.class, () -> new SnowflakeIdGenerator(1, 1))
                    .withBean(MessagePublisher.class, RecordingPublisher::new)
                    .withPropertyValues(
                            "identity-hub.audit.repository=mysql",
                            "identity-hub.audit.elasticsearch.number-of-shards=0",
                            "mybatis-plus.global-config.banner=false")
                    .withConfiguration(AutoConfigurations.of(
                            MybatisPlusAutoConfiguration.class,
                            AuditAutoConfiguration.class))
                    .run(context -> {
                        assertThat(context).hasNotFailed();
                        assertThat(context).hasSingleBean(AuditQueryService.class);
                    });
        }
    }

    @Test
    void rejectsElasticsearchWithInvalidSslVerificationMode() {
        try (MySqlTestSchema schema = MySqlTestSchema.create()) {
            DataSource dataSource = schema.dataSource();
            new ApplicationContextRunner()
                    .withBean(DataSource.class, () -> dataSource)
                    .withBean(PlatformTransactionManager.class, () -> new DataSourceTransactionManager(dataSource))
                    .withBean(ObjectMapper.class, ObjectMapper::new)
                    .withBean(SnowflakeIdGenerator.class, () -> new SnowflakeIdGenerator(1, 1))
                    .withBean(MessagePublisher.class, RecordingPublisher::new)
                    .withPropertyValues(
                            "identity-hub.audit.repository=elasticsearch",
                            "identity-hub.audit.elasticsearch.uris=http://127.0.0.1:9200",
                            "identity-hub.audit.elasticsearch.ssl-verification-mode=bogus",
                            "mybatis-plus.global-config.banner=false")
                    .withConfiguration(AutoConfigurations.of(
                            MybatisPlusAutoConfiguration.class,
                            AuditAutoConfiguration.class))
                    .run(context -> {
                        assertThat(context).hasFailed();
                        Throwable rootCause = context.getStartupFailure();
                        while (rootCause.getCause() != null) {
                            rootCause = rootCause.getCause();
                        }
                        assertThat(rootCause.getMessage())
                                .contains("elasticsearchConfigValid");
                    });
        }
    }

    @Test
    @org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(
            named = "IDENTITY_HUB_TEST_ELASTICSEARCH_URL", matches = ".+")
    void createsAuditBeansWithElasticsearchRepository() throws Exception {
        String url = System.getenv("IDENTITY_HUB_TEST_ELASTICSEARCH_URL");
        String indexName = "identity-hub-audit-autoconfig-test";
        new ApplicationContextRunner()
                .withBean(ObjectMapper.class, ObjectMapper::new)
                .withBean(SnowflakeIdGenerator.class, () -> new SnowflakeIdGenerator(1, 1))
                .withBean(MessagePublisher.class, RecordingPublisher::new)
                .withPropertyValues(
                        "identity-hub.audit.repository=elasticsearch",
                        "identity-hub.audit.elasticsearch.uris=" + url,
                        "identity-hub.audit.elasticsearch.index-name=" + indexName,
                        "identity-hub.audit.elasticsearch.number-of-shards=1",
                        "identity-hub.audit.elasticsearch.number-of-replicas=0")
                .withConfiguration(AutoConfigurations.of(AuditAutoConfiguration.class))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(AuditRecorder.class);
                    assertThat(context).hasSingleBean(AuditQueryService.class);
                    assertThat(context).hasSingleBean(AuditEventListener.class);
                    assertThat(context).hasSingleBean(AuditRetentionCleaner.class);
                    context.getBean(co.elastic.clients.elasticsearch.ElasticsearchClient.class)
                            .indices().delete(request -> request.index(indexName));
                });
    }

    /**
     * 记录型消息发布器。
     *
     * @author kewen
     * @since 2026-12-14
     */
    private static class RecordingPublisher implements MessagePublisher {

        @Override
        public PublishReceipt publish(OutboundMessage message) {
            return new PublishReceipt(UUID.randomUUID().toString(), Instant.now());
        }
    }
}
