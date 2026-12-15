package com.cu.identityhub.host.audit.internal;

import com.cu.identityhub.core.id.SnowflakeIdGenerator;
import com.cu.identityhub.host.audit.AuditEventCommand;
import com.cu.identityhub.host.audit.AuditRecorder;
import com.cu.identityhub.host.audit.internal.dispatch.AuditDispatcher;
import com.cu.identityhub.host.audit.internal.sanitize.AuditSanitizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;

/**
 * 审计记录入口实现：生成事件 ID、净化命令并交给 handoff 调度器。
 *
 * <p>本类必须在任何异常下保持静默：审计失败只能告警，不能改变调用方的返回值、
 * 异常或事务。详情内容不进入日志。</p>
 *
 * @author kewen
 * @since 2026-12-14
 */
public class DefaultAuditRecorder implements AuditRecorder {

    /** 诊断日志；只记录异常类与动作名。 */
    private static final Logger log = LoggerFactory.getLogger(DefaultAuditRecorder.class);

    /** 事件净化器。 */
    private final AuditSanitizer sanitizer;

    /** handoff 调度器。 */
    private final AuditDispatcher dispatcher;

    /** 雪花 ID 生成器。 */
    private final SnowflakeIdGenerator idGenerator;

    /**
     * 创建记录入口。
     *
     * @param sanitizer   事件净化器
     * @param dispatcher  handoff 调度器
     * @param idGenerator 雪花 ID 生成器
     */
    public DefaultAuditRecorder(AuditSanitizer sanitizer,
                                AuditDispatcher dispatcher,
                                SnowflakeIdGenerator idGenerator) {
        this.sanitizer = sanitizer;
        this.dispatcher = dispatcher;
        this.idGenerator = idGenerator;
    }

    @Override
    public void record(AuditEventCommand command) {
        try {
            if (command == null) {
                log.warn("Audit event ignored: command is null");
                return;
            }
            dispatcher.offer(sanitizer.sanitize(command, idGenerator.nextId(), Instant.now()));
        } catch (Throwable e) {
            // 契约承诺绝不向业务方抛出：净化产生的 Error（如栈溢出）同样在此隔离，
            // 只吞 RuntimeException 会让审计故障反过来改变调用方结果。
            log.warn("Audit event ignored: action={}, exception={}",
                    command == null ? null : command.action(), e.getClass().getSimpleName());
        }
    }
}
