package com.cu.identityhub.host.audit.internal.retention;

import com.cu.identityhub.host.audit.internal.config.AuditProperties;
import com.cu.identityhub.host.audit.internal.repository.AuditRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * 审计留存清理任务：按配置天数删除过期事件，具体删除方式由仓储实现负责。
 *
 * @author kewen
 * @since 2026-12-14
 */
public class AuditRetentionCleaner {

    /** 诊断日志；只记录删除数量与异常类。 */
    private static final Logger log = LoggerFactory.getLogger(AuditRetentionCleaner.class);

    /** 审计仓储。 */
    private final AuditRepository repository;

    /** 审计配置。 */
    private final AuditProperties properties;

    /**
     * 创建清理任务。
     *
     * @param repository      审计仓储
     * @param properties 审计配置
     */
    public AuditRetentionCleaner(AuditRepository repository, AuditProperties properties) {
        this.repository = repository;
        this.properties = properties;
    }

    /** 按 cron 删除超过留存期的事件；失败只告警，不影响下一次执行。 */
    @Scheduled(cron = "${identity-hub.audit.retention.cron:0 10 3 * * *}")
    public void purgeExpired() {
        Instant cutoff = Instant.now().minus(properties.getRetention().getDays(), ChronoUnit.DAYS);
        try {
            long deleted = repository.purgeBefore(cutoff,
                    properties.getRetention().getBatchSize(),
                    properties.getRetention().getMaxBatchesPerRun());
            log.info("Audit retention purge finished: deleted={}", deleted);
        } catch (RuntimeException e) {
            log.warn("Audit retention purge failed: exception={}", e.getClass().getSimpleName());
        }
    }
}
