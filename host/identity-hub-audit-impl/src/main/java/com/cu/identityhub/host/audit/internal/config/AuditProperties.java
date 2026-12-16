package com.cu.identityhub.host.audit.internal.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * 审计配置：存储选择、handoff 队列与留存清理参数。
 *
 * @author kewen
 * @since 2026-12-14
 */
@Validated
@ConfigurationProperties(prefix = "identity-hub.audit")
public class AuditProperties {

    /** 审计仓储实现；缺失或非法时启动失败。 */
    @NotNull
    private AuditRepositoryProvider repository;

    /** 发送端 handoff 配置。 */
    @Valid
    private final Dispatch dispatch = new Dispatch();

    /** 留存清理配置。 */
    @Valid
    private final Retention retention = new Retention();

    /** Elasticsearch 配置；只在 repository=elasticsearch 时生效，其余模式下可整体缺失。 */
    @Valid
    private final Elasticsearch elasticsearch = new Elasticsearch();

    public AuditRepositoryProvider getRepository() {
        return repository;
    }

    public void setRepository(AuditRepositoryProvider repository) {
        this.repository = repository;
    }

    public Dispatch getDispatch() {
        return dispatch;
    }

    public Retention getRetention() {
        return retention;
    }

    public Elasticsearch getElasticsearch() {
        return elasticsearch;
    }

    /**
     * ES 模式专属校验：uris 非空（元素非空白）、索引名非空白、账号密码必须成对出现。
     * MySQL 等其余模式下该段不做要求，避免 MySQL 部署被未使用的 ES 配置误伤。
     * 同时配置 apiKey 与账号密码时装配层以 apiKey 为准，此处只拒绝半套账号密码。
     *
     * @return ES 模式配置完整时为 true
     */
    @AssertTrue
    public boolean isElasticsearchConfigValid() {
        if (repository != AuditRepositoryProvider.ELASTICSEARCH) {
            return true;
        }
        if (elasticsearch.getUris().isEmpty()
                || elasticsearch.getUris().stream().anyMatch(uri -> uri == null || uri.isBlank())) {
            return false;
        }
        if (elasticsearch.getIndexName() == null || elasticsearch.getIndexName().isBlank()) {
            return false;
        }
        boolean hasUsername = elasticsearch.getUsername() != null && !elasticsearch.getUsername().isBlank();
        boolean hasPassword = elasticsearch.getPassword() != null && !elasticsearch.getPassword().isBlank();
        if (hasUsername != hasPassword) {
            return false;
        }
        // ES 段字段级数值约束全部收进本模式门控校验：MySQL 模式下残留的 ES 环境变量
        // （如误设分片数）不得阻断启动，与“该段可整体缺失”的承诺保持一致。
        if (!elasticsearch.isTimeoutsInRange()
                || elasticsearch.getNumberOfShards() < 1 || elasticsearch.getNumberOfShards() > 100
                || elasticsearch.getNumberOfReplicas() < 0 || elasticsearch.getNumberOfReplicas() > 100) {
            return false;
        }
        String verificationMode = elasticsearch.getSslVerificationMode();
        return verificationMode == null || verificationMode.isBlank()
                || "full".equalsIgnoreCase(verificationMode)
                || "none".equalsIgnoreCase(verificationMode);
    }

    /**
     * 发送端 handoff 配置。
     *
     * @author kewen
     * @since 2026-12-14
     */
    public static class Dispatch {

        /** 本地待发送事件上限；达到上限后拒绝新事件。上限防止误配巨值在启动时预分配超大数组。 */
        @Min(1)
        @Max(100_000)
        private int queueCapacity = 4096;

        /** 停机时排空待发送事件的时限。 */
        @NotNull
        private Duration drainTimeout = Duration.ofSeconds(5);

        /**
         * 排空时限范围：必须为正且不超过 60 秒，零/负值会让停机排空形同虚设。
         *
         * @return 范围合法时为 true
         */
        @AssertTrue
        public boolean isDrainTimeoutInRange() {
            return drainTimeout != null && !drainTimeout.isZero() && !drainTimeout.isNegative()
                    && drainTimeout.compareTo(Duration.ofSeconds(60)) <= 0;
        }

        public int getQueueCapacity() {
            return queueCapacity;
        }

        public void setQueueCapacity(int queueCapacity) {
            this.queueCapacity = queueCapacity;
        }

        public Duration getDrainTimeout() {
            return drainTimeout;
        }

        public void setDrainTimeout(Duration drainTimeout) {
            this.drainTimeout = drainTimeout;
        }
    }

    /**
     * 留存清理配置。
     *
     * @author kewen
     * @since 2026-12-14
     */
    public static class Retention {

        /** 留存天数。 */
        @Min(1)
        @Max(3_650)
        private int days = 180;

        /** 单批删除行数。 */
        @Min(1)
        @Max(10_000)
        private int batchSize = 1_000;

        /** 单次清理最多执行的批数。 */
        @Min(1)
        @Max(1_000)
        private int maxBatchesPerRun = 100;

        /** 清理任务 cron，默认每天 03:10。 */
        @NotBlank
        private String cron = "0 10 3 * * *";

        public int getDays() {
            return days;
        }

        public void setDays(int days) {
            this.days = days;
        }

        public int getBatchSize() {
            return batchSize;
        }

        public void setBatchSize(int batchSize) {
            this.batchSize = batchSize;
        }

        public int getMaxBatchesPerRun() {
            return maxBatchesPerRun;
        }

        public void setMaxBatchesPerRun(int maxBatchesPerRun) {
            this.maxBatchesPerRun = maxBatchesPerRun;
        }

        public String getCron() {
            return cron;
        }

        public void setCron(String cron) {
            this.cron = cron;
        }
    }

    /**
     * Elasticsearch 配置。
     *
     * <p>只在 {@code repository=elasticsearch} 时被使用；密码与 API Key 只能经配置或
     * 环境变量注入，不得写死在仓库配置文件文本中，装配与日志均不得输出其值。
     * 本段不使用字段级约束注解，全部数值与格式校验集中在父类的模式门控校验中，
     * 避免 MySQL 模式被残留的 ES 配置项阻断启动。</p>
     *
     * @author kewen
     * @since 2026-12-16
     */
    public static class Elasticsearch {

        /** ES 节点地址列表，如 http://127.0.0.1:9200。 */
        private List<String> uris = new ArrayList<>();

        /** 基本认证用户名，与 password 成对配置；同时配置 apiKey 时以 apiKey 为准。 */
        private String username;

        /** 基本认证密码，经环境变量注入。 */
        private String password;

        /** API Key（Base64 编码的 id:key），经环境变量注入；优先于账号密码。 */
        private String apiKey;

        /** 建立连接超时。 */
        private Duration connectTimeout = Duration.ofSeconds(5);

        /** 请求socket超时（读超时）。 */
        private Duration socketTimeout = Duration.ofSeconds(30);

        /** 审计索引名称。 */
        private String indexName = "identity-hub-audit-v1";

        /** 主分片数，只在应用自建索引时生效。 */
        private int numberOfShards = 1;

        /** 副本数，只在应用自建索引时生效；单节点集群应配 0。 */
        private int numberOfReplicas = 1;

        /**
         * CA 证书文件路径（PEM），供 https 连接校验自签 CA 集群；为空时使用 JVM 默认信任库。
         * 只记录路径不记录证书内容；文件不可读或内容非法时装配失败。
         */
        private String sslCaCertPath;

        /** TLS 主机名校验模式：full（默认，校验主机名）或 none（不校验主机名，仍校验证书链）。 */
        private String sslVerificationMode = "full";

        /**
         * 超时范围校验（由父类的模式门控校验调用）：连接超时与 socket 超时都必须为正，
         * 连接超时不超过 60 秒、socket 超时不超过 300 秒，防止误配为零/负值导致连接立即失败或长久挂起。
         *
         * @return 范围合法时为 true
         */
        public boolean isTimeoutsInRange() {
            return connectTimeout != null && !connectTimeout.isZero() && !connectTimeout.isNegative()
                    && connectTimeout.compareTo(Duration.ofSeconds(60)) <= 0
                    && socketTimeout != null && !socketTimeout.isZero() && !socketTimeout.isNegative()
                    && socketTimeout.compareTo(Duration.ofSeconds(300)) <= 0;
        }

        public List<String> getUris() {
            return uris;
        }

        public void setUris(List<String> uris) {
            this.uris = uris == null ? new ArrayList<>() : uris;
        }

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }

        public Duration getConnectTimeout() {
            return connectTimeout;
        }

        public void setConnectTimeout(Duration connectTimeout) {
            this.connectTimeout = connectTimeout;
        }

        public Duration getSocketTimeout() {
            return socketTimeout;
        }

        public void setSocketTimeout(Duration socketTimeout) {
            this.socketTimeout = socketTimeout;
        }

        public String getIndexName() {
            return indexName;
        }

        public void setIndexName(String indexName) {
            this.indexName = indexName;
        }

        public int getNumberOfShards() {
            return numberOfShards;
        }

        public void setNumberOfShards(int numberOfShards) {
            this.numberOfShards = numberOfShards;
        }

        public int getNumberOfReplicas() {
            return numberOfReplicas;
        }

        public void setNumberOfReplicas(int numberOfReplicas) {
            this.numberOfReplicas = numberOfReplicas;
        }

        public String getSslCaCertPath() {
            return sslCaCertPath;
        }

        public void setSslCaCertPath(String sslCaCertPath) {
            this.sslCaCertPath = sslCaCertPath;
        }

        public String getSslVerificationMode() {
            return sslVerificationMode;
        }

        public void setSslVerificationMode(String sslVerificationMode) {
            this.sslVerificationMode = sslVerificationMode;
        }
    }
}
