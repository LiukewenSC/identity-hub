package com.cu.identityhub.host.audit;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 管理端写操作审计注解：MVC 拦截器自动补充操作者、客户端信息、结果与目标标识。
 *
 * <p>只适用于管理端 HTTP 写操作，不用于登录内核或需要变更前后上下文的业务动作；
 * 注解无法表达 diff，也不应把请求体或敏感参数写入审计。</p>
 *
 * @author kewen
 * @since 2026-12-14
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface Audited {

    /**
     * 稳定动作名，例如 {@code admin.user.password_reset}。
     *
     * @return 动作名
     */
    String action();

    /**
     * 目标类型，例如 {@code USER}、{@code APPLICATION_INSTANCE}。
     *
     * @return 目标类型
     */
    String targetType();

    /**
     * 事件类别，默认管理操作。
     *
     * @return 事件类别
     */
    AuditCategory category() default AuditCategory.ADMIN_OP;

    /**
     * 目标标识所在的路径变量或请求参数名；为空时使用 {@code id}。
     *
     * @return 参数名
     */
    String targetIdParam() default "";
}
