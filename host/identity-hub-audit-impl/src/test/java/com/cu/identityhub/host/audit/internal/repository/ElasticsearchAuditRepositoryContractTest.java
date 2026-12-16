package com.cu.identityhub.host.audit.internal.repository;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import com.cu.identityhub.host.audit.internal.config.AuditProperties;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.testcontainers.elasticsearch.ElasticsearchContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.io.IOException;
import java.util.List;

/**
 * 使用 Testcontainers Elasticsearch 8 容器运行审计仓储共享契约。
 *
 * <p>索引在 setup 时按生产装配的确保逻辑创建（单分片零副本）；reset 用 match_all 删除清数据，
 * afterSave 显式刷新以消除搜索近实时延迟对契约断言的影响。无 Docker 时整类跳过，
 * 跳过不等于通过，具备 Docker 的环境必须真实运行。</p>
 *
 * @author kewen
 * @since 2026-12-16
 */
@Testcontainers(disabledWithoutDocker = true)
class ElasticsearchAuditRepositoryContractTest extends AuditRepositoryContractTest {

    /** 本地 ES 索引名。 */
    private static final String INDEX_NAME = "identity-hub-audit-contract-test";

    /** ES 容器：单节点、关闭安全域，与客户端 8.19.x 同大版本。 */
    @Container
    static final ElasticsearchContainer container = createContainer();

    private static ElasticsearchContainer createContainer() {
        ElasticsearchContainer esContainer = new ElasticsearchContainer(
                DockerImageName.parse("docker.elastic.co/elasticsearch/elasticsearch:8.19.2"));
        esContainer.withEnv("discovery.type", "single-node");
        esContainer.withEnv("xpack.security.enabled", "false");
        // 等待策略由 ElasticsearchContainer 内置（等 9200 端口 HTTP 就绪），不另行覆盖。
        return esContainer;
    }

    /** 被测存储。 */
    private static AuditRepository repository;

    /** ES 客户端。 */
    private static ElasticsearchClient client;

    /** 传输层，整类结束时关闭。 */
    private static RestClientTransport transport;

    @BeforeAll
    static void setUp() throws Exception {
        AuditProperties.Elasticsearch elasticsearch = new AuditProperties.Elasticsearch();
        elasticsearch.setUris(List.of("http://" + container.getHttpHostAddress()));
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
        if (transport != null) {
            transport.close();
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
}
