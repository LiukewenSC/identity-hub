package com.cu.identityhub.host.audit.internal.repository;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import com.cu.identityhub.host.audit.internal.config.AuditProperties;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.io.IOException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 本地 Elasticsearch 契约冒烟：通过环境变量启用，用于无 Docker 时在真实 ES 8 集群上跑共享契约。
 *
 * <p>设置 {@code IDENTITY_HUB_TEST_ELASTICSEARCH_URL}（及可选的
 * {@code IDENTITY_HUB_TEST_ELASTICSEARCH_USERNAME}/{@code _PASSWORD}/{@code _API_KEY}）后运行；
 * 未设置时整类跳过。每次运行使用随机后缀索引并在结束时删除，不污染目标集群的审计索引。
 * Testcontainers 契约测试仍是正式验证路径，本类不替代它。</p>
 *
 * @author kewen
 * @since 2026-12-16
 */
@EnabledIfEnvironmentVariable(named = "IDENTITY_HUB_TEST_ELASTICSEARCH_URL", matches = ".+")
class LocalElasticsearchAuditRepositoryContractTest extends AuditRepositoryContractTest {

    /** 本次运行专用索引名。 */
    private static final String INDEX_NAME =
            "ih-audit-local-test-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);

    /** 被测存储。 */
    private static AuditRepository repository;

    /** ES 客户端。 */
    private static ElasticsearchClient client;

    /** 传输层，整类结束时关闭。 */
    private static RestClientTransport transport;

    @BeforeAll
    static void setUp() throws Exception {
        AuditProperties.Elasticsearch elasticsearch = new AuditProperties.Elasticsearch();
        elasticsearch.setUris(List.of(System.getenv("IDENTITY_HUB_TEST_ELASTICSEARCH_URL")));
        elasticsearch.setUsername(envOrNull("IDENTITY_HUB_TEST_ELASTICSEARCH_USERNAME"));
        elasticsearch.setPassword(envOrNull("IDENTITY_HUB_TEST_ELASTICSEARCH_PASSWORD"));
        elasticsearch.setApiKey(envOrNull("IDENTITY_HUB_TEST_ELASTICSEARCH_API_KEY"));
        elasticsearch.setIndexName(INDEX_NAME);
        elasticsearch.setNumberOfShards(1);
        elasticsearch.setNumberOfReplicas(0);
        transport = ElasticsearchAuditPersistenceConfiguration.createTransport(elasticsearch);
        client = new ElasticsearchClient(transport);
        ElasticsearchAuditPersistenceConfiguration.ensureIndex(client, elasticsearch);
        repository = new ElasticsearchAuditRepository(client, INDEX_NAME);
    }

    @AfterAll
    static void tearDown() throws Exception {
        try {
            if (client != null) {
                client.indices().delete(request -> request.index(INDEX_NAME));
            }
        } finally {
            if (transport != null) {
                transport.close();
            }
        }
    }

    @Override
    protected AuditRepository repository() {
        return repository;
    }

    @Override
    protected void reset() {
        try {
            client.deleteByQuery(request -> request
                    .index(INDEX_NAME)
                    .query(query -> query.matchAll(matchAll -> matchAll))
                    .refresh(true));
        } catch (IOException e) {
            throw new IllegalStateException("Failed to reset elasticsearch audit index", e);
        }
    }

    @Override
    protected void afterSave() {
        try {
            client.indices().refresh(request -> request.index(INDEX_NAME));
        } catch (IOException e) {
            throw new IllegalStateException("Failed to refresh elasticsearch audit index", e);
        }
    }

    @Test
    void ensureIndexToleratesConcurrentCreation() throws Exception {
        // 多实例首次部署并发启动：exists 与 create 之间另一实例可能先建好索引，
        // 落败方的已存在错误必须被当作就绪，而不是启动失败。
        String racedIndex = INDEX_NAME + "-race";
        AuditProperties.Elasticsearch elasticsearch = new AuditProperties.Elasticsearch();
        elasticsearch.setIndexName(racedIndex);
        elasticsearch.setNumberOfShards(1);
        elasticsearch.setNumberOfReplicas(0);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch start = new CountDownLatch(1);
            java.util.concurrent.Callable<Void> ensure = () -> {
                start.await();
                ElasticsearchAuditPersistenceConfiguration.ensureIndex(client, elasticsearch);
                return null;
            };
            Future<Void> first = executor.submit(ensure);
            Future<Void> second = executor.submit(ensure);
            start.countDown();
            first.get();
            second.get();
            assertThat(client.indices().exists(request -> request.index(racedIndex)).value()).isTrue();
        } finally {
            executor.shutdownNow();
            client.indices().delete(request -> request.index(racedIndex));
        }
    }

    private static String envOrNull(String name) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? null : value;
    }
}
