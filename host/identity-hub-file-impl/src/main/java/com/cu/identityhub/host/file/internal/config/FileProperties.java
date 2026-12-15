package com.cu.identityhub.host.file.internal.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 文件存储配置：后端选择、各后端参数与按业务类型的策略。
 *
 * <p>{@code provider} 不在绑定层做非空校验，缺失与非法由启动守卫统一给出明确文案，
 * 与缓存配置的守卫方式保持一致。</p>
 *
 * @author kewen
 * @since 2026-12-15
 */
@Validated
@ConfigurationProperties(prefix = "identity-hub.file")
public class FileProperties {

    /** 当前激活的存储后端；缺失或非法时启动失败，不静默回退。 */
    private FileStorageProvider provider;

    /** database 后端配置。 */
    @Valid
    private final Database database = new Database();

    /** local 后端配置。 */
    @Valid
    private final Local local = new Local();

    /** s3 后端配置。 */
    @Valid
    private final S3 s3 = new S3();

    /** 按业务类型声明的策略；未配置的业务类型回退到内置默认策略，再无则拒绝写入。 */
    private final Map<String, @Valid Policy> policies = new LinkedHashMap<>();

    public FileStorageProvider getProvider() {
        return provider;
    }

    public void setProvider(FileStorageProvider provider) {
        this.provider = provider;
    }

    public Database getDatabase() {
        return database;
    }

    public Local getLocal() {
        return local;
    }

    public S3 getS3() {
        return s3;
    }

    public Map<String, Policy> getPolicies() {
        return policies;
    }

    /**
     * database 后端配置。
     *
     * @author kewen
     * @since 2026-12-15
     */
    public static class Database {

        /** database 后端单文件硬上限（字节），与业务策略上限取小者生效，防止大 Blob 拖垮 MySQL。 */
        @Min(1)
        private long maxSizeBytes = 10L * 1024 * 1024;

        public long getMaxSizeBytes() {
            return maxSizeBytes;
        }

        public void setMaxSizeBytes(long maxSizeBytes) {
            this.maxSizeBytes = maxSizeBytes;
        }
    }

    /**
     * local 后端配置。
     *
     * @author kewen
     * @since 2026-12-15
     */
    public static class Local {

        /** 文件存放根目录，相对路径相对于进程工作目录。 */
        private String basePath = "data/files";

        public String getBasePath() {
            return basePath;
        }

        public void setBasePath(String basePath) {
            this.basePath = basePath;
        }
    }

    /**
     * s3 兼容对象存储配置。访问密钥只能经环境变量注入，不得写入仓库配置文本或数据库。
     *
     * @author kewen
     * @since 2026-12-15
     */
    public static class S3 {

        /** S3 兼容端点；为空时使用 AWS 默认端点。 */
        private String endpoint;

        /** 区域；自建端点下可用任意值占位，默认 us-east-1。 */
        private String region = "us-east-1";

        /** 目标存储桶名，须预置为私有桶。 */
        private String bucket;

        /** 访问密钥 ID，经环境变量注入。 */
        private String accessKey;

        /** 访问密钥，经环境变量注入。 */
        private String secretKey;

        /** 是否使用 path-style 访问；为空时自建端点默认开启、AWS 默认端点默认关闭。 */
        private Boolean pathStyleAccess;

        public String getEndpoint() {
            return endpoint;
        }

        public void setEndpoint(String endpoint) {
            this.endpoint = endpoint;
        }

        public String getRegion() {
            return region;
        }

        public void setRegion(String region) {
            this.region = region;
        }

        public String getBucket() {
            return bucket;
        }

        public void setBucket(String bucket) {
            this.bucket = bucket;
        }

        public String getAccessKey() {
            return accessKey;
        }

        public void setAccessKey(String accessKey) {
            this.accessKey = accessKey;
        }

        public String getSecretKey() {
            return secretKey;
        }

        public void setSecretKey(String secretKey) {
            this.secretKey = secretKey;
        }

        public Boolean getPathStyleAccess() {
            return pathStyleAccess;
        }

        public void setPathStyleAccess(Boolean pathStyleAccess) {
            this.pathStyleAccess = pathStyleAccess;
        }
    }

    /**
     * 单个业务类型的文件策略：大小上限与允许的内容类型集合。
     *
     * @author kewen
     * @since 2026-12-15
     */
    public static class Policy {

        /**
         * 该业务类型单文件大小上限（字节）。0 表示未配置：策略解析时逐字段回退内置默认，
         * 故不在绑定层做非空下限校验（回退语义由 FilePolicyResolver 承担）。
         */
        private long maxSizeBytes;

        /** 该业务类型允许的嗅探后内容类型集合，如 image/png。 */
        private List<String> allowedContentTypes = new ArrayList<>();

        public long getMaxSizeBytes() {
            return maxSizeBytes;
        }

        public void setMaxSizeBytes(long maxSizeBytes) {
            this.maxSizeBytes = maxSizeBytes;
        }

        public List<String> getAllowedContentTypes() {
            return allowedContentTypes;
        }

        public void setAllowedContentTypes(List<String> allowedContentTypes) {
            this.allowedContentTypes = allowedContentTypes;
        }
    }
}
