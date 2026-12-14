package com.cu.identityhub.host.audit;

/**
 * 审计记录入口：调用方只提交语义命令，实现负责净化、异步投递与失败隔离。
 *
 * <p>实现契约：方法 MUST NOT 抛出异常、MUST NOT 阻塞请求线程、MUST NOT 访问业务服务。
 * 审计通道故障不能改变原业务流程的返回值、异常或事务。</p>
 *
 * @author kewen
 * @since 2026-12-14
 */
@FunctionalInterface
public interface AuditRecorder {

    /**
     * 记录一条审计事件；无效命令与投递失败由实现吞掉并告警。
     *
     * @param command 审计事件命令
     */
    void record(AuditEventCommand command);
}
