package com.cu.identityhub.host.audit;

import com.cu.identityhub.core.id.SnowflakeIdGenerator;
import com.cu.identityhub.mq.MessagePublisher;
import com.cu.identityhub.host.audit.internal.DefaultAuditRecorder;
import com.cu.identityhub.host.audit.internal.config.AuditProperties;
import com.cu.identityhub.host.audit.internal.web.AuditResultCodeExceptionResolver;
import com.cu.identityhub.host.audit.internal.web.AuditWebInterceptor;
import com.cu.identityhub.host.audit.internal.web.AuditWebMvcConfiguration;
import com.cu.identityhub.host.audit.internal.consume.AuditEventListener;
import com.cu.identityhub.host.audit.internal.dispatch.AuditDispatcher;
import com.cu.identityhub.host.audit.internal.query.DefaultAuditQueryService;
import com.cu.identityhub.host.audit.internal.retention.AuditRetentionCleaner;
import com.cu.identityhub.host.audit.internal.sanitize.AuditSanitizer;
import com.cu.identityhub.host.audit.internal.repository.AuditPersistenceConfiguration;
import com.cu.identityhub.host.audit.internal.repository.ElasticsearchAuditPersistenceConfiguration;
import com.cu.identityhub.host.audit.internal.repository.AuditRepository;
import com.cu.identityhub.host.audit.internal.repository.AuditRepositoryGuard;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.EnableScheduling;
import tools.jackson.databind.ObjectMapper;

/**
 * 审计自动装配：记录入口、异步调度、消息消费者、查询服务、留存清理与管理操作 Web 拦截器。
 *
 * <p>仓储实现由 {@link AuditPersistenceConfiguration} 与
 * {@link ElasticsearchAuditPersistenceConfiguration} 按配置模式分别条件装配；同一时刻只有一个
 * {@link AuditRepository} Bean，缺失或 provider 不匹配由 {@link AuditRepositoryGuard} 拒绝启动。</p>
 *
 * @author kewen
 * @since 2026-12-14
 */
@AutoConfiguration(afterName = {
        "com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration",
        "com.cu.identityhub.mq.internal.MqConfiguration",
        "org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration"
})
@EnableConfigurationProperties(AuditProperties.class)
@EnableScheduling
@Import({AuditPersistenceConfiguration.class, ElasticsearchAuditPersistenceConfiguration.class,
        AuditWebMvcConfiguration.class})
public class AuditAutoConfiguration {

    /**
     * 创建审计净化器。
     *
     * @param objectMapper JSON 序列化器
     * @return 审计净化器
     */
    @Bean
    public AuditSanitizer auditSanitizer(ObjectMapper objectMapper) {
        return new AuditSanitizer(objectMapper);
    }

    /**
     * 创建审计 handoff 调度器。
     *
     * @param publisher  消息发送入口
     * @param properties 审计配置
     * @return 审计调度器
     */
    @Bean
    public AuditDispatcher auditDispatcher(MessagePublisher publisher, AuditProperties properties) {
        return new AuditDispatcher(publisher, properties);
    }

    /**
     * 创建审计记录入口。
     *
     * @param sanitizer   审计净化器
     * @param dispatcher  审计调度器
     * @param idGenerator 事件 ID 生成器
     * @return 审计记录入口
     */
    @Bean
    @ConditionalOnMissingBean(AuditRecorder.class)
    public AuditRecorder auditRecorder(AuditSanitizer sanitizer, AuditDispatcher dispatcher,
                                       SnowflakeIdGenerator idGenerator) {
        return new DefaultAuditRecorder(sanitizer, dispatcher, idGenerator);
    }

    /**
     * 创建存储装配守卫。
     *
     * @param properties 审计配置
     * @param repositories     仓储实现提供者
     * @return 存储装配守卫
     */
    @Bean
    public AuditRepositoryGuard auditRepositoryGuard(AuditProperties properties,
                                           org.springframework.beans.factory.ObjectProvider<AuditRepository> repositories) {
        return new AuditRepositoryGuard(properties, repositories);
    }

    /**
     * 创建审计消息监听器；只有仓储实现存在时才注册，避免无落库消费者。
     *
     * @param repository 审计仓储
     * @return 审计消息监听器
     */
    @Bean
    @ConditionalOnBean(AuditRepository.class)
    public AuditEventListener auditEventListener(AuditRepository repository) {
        return new AuditEventListener(repository);
    }

    /**
     * 创建审计查询服务。
     *
     * @param repository 审计仓储
     * @return 审计查询服务
     */
    @Bean
    @ConditionalOnBean(AuditRepository.class)
    @ConditionalOnMissingBean(AuditQueryService.class)
    public AuditQueryService auditQueryService(AuditRepository repository) {
        return new DefaultAuditQueryService(repository);
    }

    /**
     * 创建留存清理任务。
     *
     * @param repository      审计仓储
     * @param properties 审计配置
     * @return 留存清理任务
     */
    @Bean
    @ConditionalOnBean(AuditRepository.class)
    public AuditRetentionCleaner auditRetentionCleaner(AuditRepository repository, AuditProperties properties) {
        return new AuditRetentionCleaner(repository, properties);
    }

    /**
     * 创建管理操作审计 Web 拦截器。
     *
     * @param recorder 审计记录入口
     * @return 审计 Web 拦截器
     */
    @Bean
    @ConditionalOnMissingBean(AuditWebInterceptor.class)
    public AuditWebInterceptor auditWebInterceptor(AuditRecorder recorder) {
        return new AuditWebInterceptor(recorder);
    }

    /**
     * 创建审计结果码异常解析器：只写请求属性并放行解析器链，不产生响应。
     *
     * @return 结果码异常解析器
     */
    @Bean
    @ConditionalOnMissingBean(AuditResultCodeExceptionResolver.class)
    public AuditResultCodeExceptionResolver auditResultCodeExceptionResolver() {
        return new AuditResultCodeExceptionResolver();
    }
}
