package com.cu.identityhub.host.audit.internal.repository;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.BulkIndexByScrollFailure;
import co.elastic.clients.elasticsearch.core.DeleteByQueryResponse;
import com.cu.identityhub.host.audit.internal.config.AuditProperties;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 验证 ES 装配的 TLS 前置条件与留存清理的部分失败处理。
 *
 * @author kewen
 * @since 2026-12-16
 */
class ElasticsearchAuditPersistenceConfigurationTest {

    @Test
    void rejectsUnreadableCaCertPathForHttps() {
        AuditProperties.Elasticsearch elasticsearch = new AuditProperties.Elasticsearch();
        elasticsearch.setUris(List.of("https://127.0.0.1:9200"));
        elasticsearch.setSslCaCertPath("no-such-dir/audit-es-ca.pem");

        assertThatThrownBy(() -> ElasticsearchAuditPersistenceConfiguration.createTransport(elasticsearch))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("no-such-dir/audit-es-ca.pem");
    }

    @Test
    void httpUrisDoNotRequireOrLoadCaCertificate() {
        AuditProperties.Elasticsearch elasticsearch = new AuditProperties.Elasticsearch();
        elasticsearch.setUris(List.of("http://127.0.0.1:9200"));
        elasticsearch.setSslCaCertPath("no-such-dir/audit-es-ca.pem");

        // http 不走 TLS：即使残留了无效的证书路径也不会尝试加载或阻断装配。
        ElasticsearchAuditPersistenceConfiguration.createTransport(elasticsearch);
    }

    @Test
    void purgeBeforeRejectsShardFailures() throws Exception {
        ElasticsearchClient client = mock(ElasticsearchClient.class);
        BulkIndexByScrollFailure failure = BulkIndexByScrollFailure.of(entry -> entry
                .id("0").index("test-index").status(500)
                .cause(cause -> cause.type("es_failure").reason("boom")));
        DeleteByQueryResponse response = DeleteByQueryResponse.of(result ->
                result.deleted(0L).failures(List.of(failure)));
        when(client.deleteByQuery(any(Function.class))).thenReturn(response);
        ElasticsearchAuditRepository repository = new ElasticsearchAuditRepository(client, "test-index");

        assertThatThrownBy(() -> repository.purgeBefore(Instant.now(), 1000, 100))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("purgeBefore")
                .hasMessageContaining("failures=1");
    }

    @Test
    void purgeBeforeRejectsTimedOutResponse() throws Exception {
        ElasticsearchClient client = mock(ElasticsearchClient.class);
        when(client.deleteByQuery(any(Function.class))).thenReturn(DeleteByQueryResponse.of(response ->
                response.deleted(5L).timedOut(true)));
        ElasticsearchAuditRepository repository = new ElasticsearchAuditRepository(client, "test-index");

        assertThatThrownBy(() -> repository.purgeBefore(Instant.now(), 1000, 100))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("timedOut=true");
    }
}
