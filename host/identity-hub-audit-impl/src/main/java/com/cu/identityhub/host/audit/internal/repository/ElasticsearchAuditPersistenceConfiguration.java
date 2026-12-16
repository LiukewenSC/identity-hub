package com.cu.identityhub.host.audit.internal.repository;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.ElasticsearchException;
import co.elastic.clients.elasticsearch._types.mapping.Property;
import co.elastic.clients.elasticsearch._types.mapping.TypeMapping;
import co.elastic.clients.elasticsearch.indices.IndexSettings;
import co.elastic.clients.json.jackson.Jackson3JsonpMapper;
import co.elastic.clients.transport.rest_client.RestClientTransport;
import com.cu.identityhub.host.audit.internal.config.AuditProperties;
import org.apache.http.HttpHost;
import org.apache.http.auth.AuthScope;
import org.apache.http.auth.UsernamePasswordCredentials;
import org.apache.http.impl.client.BasicCredentialsProvider;
import org.apache.http.conn.ssl.NoopHostnameVerifier;
import org.apache.http.message.BasicHeader;
import org.elasticsearch.client.ResponseException;
import org.elasticsearch.client.RestClient;
import org.elasticsearch.client.RestClientBuilder;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Elasticsearch 审计持久化装配：只在 {@code identity-hub.audit.repository=elasticsearch} 时注册客户端与仓储。
 *
 * <p>客户端手动构建（不走 Spring Data ES 自动装配），MySQL 模式下不创建任何 ES 连接。
 * 创建仓储前确保索引就绪：索引不存在时按内置 mapping 与配置的分片/副本参数创建，
 * 已存在则保留数据不动。ES 不可达或创建失败时拒绝启动，与“不静默回退”风格一致；
 * 失败信息只包含索引名，不携带地址凭据与请求内容。</p>
 *
 * @author kewen
 * @since 2026-12-16
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "identity-hub.audit", name = "repository", havingValue = "elasticsearch")
public class ElasticsearchAuditPersistenceConfiguration {

    /** 深分页服务契约的最大窗口：偏移上限 10000 + 页大小上限 100。 */
    private static final int MAX_RESULT_WINDOW = 10_100;

    /**
     * 创建 ES 传输层。构造本身不连接集群，连接在首次请求（确保索引）时发生。
     *
     * @param properties 审计配置
     * @return ES 传输层
     */
    @Bean(destroyMethod = "close")
    public RestClientTransport elasticsearchTransport(AuditProperties properties) {
        return createTransport(properties.getElasticsearch());
    }

    /**
     * 创建 ES 客户端。
     *
     * @param transport 传输层
     * @return ES 客户端
     */
    @Bean
    public ElasticsearchClient elasticsearchClient(RestClientTransport transport) {
        return new ElasticsearchClient(transport);
    }

    /**
     * 创建 ES 审计仓储；构建前先确保索引存在。
     *
     * @param client     ES 客户端
     * @param properties 审计配置
     * @return 审计仓储
     * @throws IllegalStateException 索引确保失败时抛出，拒绝启动
     */
    @Bean
    public AuditRepository auditRepository(ElasticsearchClient client, AuditProperties properties) {
        AuditProperties.Elasticsearch elasticsearch = properties.getElasticsearch();
        ensureIndex(client, elasticsearch);
        return new ElasticsearchAuditRepository(client, elasticsearch.getIndexName());
    }

    /**
     * 按给定 ES 配置构建传输层：优先 API Key，其次账号密码；超时取配置值。
     * https 节点在配置了 CA 证书路径时对其校验证书链（自签 CA 集群），
     * verification-mode=none 时跳过主机名校验但仍校验证书链。
     * 供生产装配与契约测试子类共用同一构建逻辑，避免测试侧另拼一套。
     *
     * @param elasticsearch ES 配置
     * @return 传输层
     * @throws IllegalStateException CA 证书加载失败时抛出（消息只含路径）
     */
    static RestClientTransport createTransport(AuditProperties.Elasticsearch elasticsearch) {
        HttpHost[] hosts = elasticsearch.getUris().stream()
                .map(HttpHost::create)
                .toArray(HttpHost[]::new);
        RestClientBuilder builder = RestClient.builder(hosts)
                .setRequestConfigCallback(requestConfig -> requestConfig
                        .setConnectTimeout((int) elasticsearch.getConnectTimeout().toMillis())
                        .setSocketTimeout((int) elasticsearch.getSocketTimeout().toMillis()));
        BasicCredentialsProvider credentialsProvider = null;
        if (elasticsearch.getApiKey() != null && !elasticsearch.getApiKey().isBlank()) {
            builder.setDefaultHeaders(new BasicHeader[]{
                    new BasicHeader("Authorization", "ApiKey " + elasticsearch.getApiKey())});
        } else if (elasticsearch.getUsername() != null && !elasticsearch.getUsername().isBlank()) {
            credentialsProvider = new BasicCredentialsProvider();
            for (HttpHost host : hosts) {
                credentialsProvider.setCredentials(
                        new AuthScope(host.getHostName(), host.getPort()),
                        new UsernamePasswordCredentials(
                                elasticsearch.getUsername(), elasticsearch.getPassword()));
            }
        }
        boolean https = java.util.Arrays.stream(hosts)
                .anyMatch(host -> "https".equalsIgnoreCase(host.getSchemeName()));
        SSLContext sslContext = https && elasticsearch.getSslCaCertPath() != null
                && !elasticsearch.getSslCaCertPath().isBlank()
                ? loadSslContext(elasticsearch.getSslCaCertPath()) : null;
        HostnameVerifier hostnameVerifier = https
                && "none".equalsIgnoreCase(elasticsearch.getSslVerificationMode())
                ? NoopHostnameVerifier.INSTANCE : null;
        BasicCredentialsProvider effectiveCredentials = credentialsProvider;
        if (effectiveCredentials != null || sslContext != null || hostnameVerifier != null) {
            builder.setHttpClientConfigCallback(httpClientBuilder -> {
                if (effectiveCredentials != null) {
                    httpClientBuilder.setDefaultCredentialsProvider(effectiveCredentials);
                }
                if (sslContext != null) {
                    httpClientBuilder.setSSLContext(sslContext);
                }
                if (hostnameVerifier != null) {
                    httpClientBuilder.setSSLHostnameVerifier(hostnameVerifier);
                }
                return httpClientBuilder;
            });
        }
        // 传输层 JSON 映射与项目其余部分一致走 Jackson 3（tools.jackson），
        // 不引入 Jackson 2 databind，避免同一进程内两套 Jackson 并存。
        return new RestClientTransport(builder.build(), new Jackson3JsonpMapper());
    }

    private static SSLContext loadSslContext(String caCertPath) {
        try (InputStream input = Files.newInputStream(Path.of(caCertPath))) {
            CertificateFactory factory = CertificateFactory.getInstance("X.509");
            Certificate certificate = factory.generateCertificate(input);
            KeyStore keyStore = KeyStore.getInstance(KeyStore.getDefaultType());
            keyStore.load(null, null);
            keyStore.setCertificateEntry("audit-elasticsearch-ca", certificate);
            TrustManagerFactory trustManagerFactory = TrustManagerFactory
                    .getInstance(TrustManagerFactory.getDefaultAlgorithm());
            trustManagerFactory.init(keyStore);
            SSLContext sslContext = SSLContext.getInstance("TLS");
            sslContext.init(null, trustManagerFactory.getTrustManagers(), null);
            return sslContext;
        } catch (Exception e) {
            throw new IllegalStateException(
                    "Failed to load Elasticsearch CA certificate: " + caCertPath, e);
        }
    }

    /**
     * 确保审计索引就绪：不存在则创建，存在则保留。供生产装配与测试子类共用。
     *
     * @param client        ES 客户端
     * @param elasticsearch ES 配置
     * @throws IllegalStateException ES 不可达或创建失败时抛出
     */
    static void ensureIndex(ElasticsearchClient client, AuditProperties.Elasticsearch elasticsearch) {
        String indexName = elasticsearch.getIndexName();
        try {
            if (client.indices().exists(request -> request.index(indexName)).value()) {
                return;
            }
            try {
                var response = client.indices().create(request -> request
                        .index(indexName)
                        .settings(settings(elasticsearch))
                        .mappings(mappings()));
                if (!response.acknowledged()) {
                    throw new IllegalStateException(
                            "Failed to ensure audit index: " + indexName + " (not acknowledged)");
                }
            } catch (ElasticsearchException | ResponseException e) {
                // 多实例首次部署并发启动的竞态：exists 检查与 create 之间另一实例可能已建好索引，
                // 落败方收到已存在错误。此时复查 exists 命中即视为就绪，避免滚动发布抖动一台实例。
                if (indexExists(client, indexName)) {
                    return;
                }
                throw new IllegalStateException("Failed to ensure audit index: " + indexName, e);
            }
        } catch (IOException | ElasticsearchException e) {
            // 类型化/传输层 ES 异常（ResponseException 是 IOException 子类）统一包装：
            // 失败信息只含索引名，不把原始错误响应或请求内容带进启动栈（外层 exists 调用同样可能抛出）。
            throw new IllegalStateException("Failed to ensure audit index: " + indexName, e);
        }
    }

    private static boolean indexExists(ElasticsearchClient client, String indexName) {
        try {
            return client.indices().exists(request -> request.index(indexName)).value();
        } catch (IOException e) {
            return false;
        }
    }

    private static IndexSettings settings(AuditProperties.Elasticsearch elasticsearch) {
        return IndexSettings.of(settings -> settings
                .numberOfShards(String.valueOf(elasticsearch.getNumberOfShards()))
                .numberOfReplicas(String.valueOf(elasticsearch.getNumberOfReplicas()))
                .maxResultWindow(MAX_RESULT_WINDOW));
    }

    private static TypeMapping mappings() {
        Map<String, Property> properties = new LinkedHashMap<>();
        properties.put("eventId", Property.of(p -> p.long_(longProperty -> longProperty.index(true))));
        // occurredAt 以 epoch 毫秒 long 存储：范围过滤与排序都是纯数值语义，无需日期格式化解析。
        properties.put("occurredAt", Property.of(p -> p.long_(longProperty -> longProperty.index(true))));
        // 过滤字段全部 keyword 精确匹配，不参与过滤的展示字段关闭索引只存不搜。
        for (String field : new String[]{
                "category", "action", "outcome", "actorType", "actorId", "targetType", "targetId",
                "applicationInstanceId", "authnSourceInstanceId", "loginStateId", "traceId", "ip",
                "resultCode"}) {
            properties.put(field, Property.of(p -> p.keyword(keyword -> keyword.index(true))));
        }
        for (String field : new String[]{"actorName", "targetName", "userAgent", "requestPath"}) {
            properties.put(field, Property.of(p -> p.keyword(keyword -> keyword.index(false))));
        }
        // detailJson 同时是全文检索字段：standard 分词，原文在 _source 中保留供详情还原，
        // 不展开动态对象，避免随调用方键名累积出现 mapping 字段数爆炸。
        properties.put("detailJson", Property.of(p -> p.text(text -> text.analyzer("standard"))));
        return TypeMapping.of(mapping -> mapping.properties(properties));
    }
}
