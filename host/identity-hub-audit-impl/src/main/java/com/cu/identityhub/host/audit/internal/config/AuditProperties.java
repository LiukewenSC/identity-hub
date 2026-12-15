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
}
