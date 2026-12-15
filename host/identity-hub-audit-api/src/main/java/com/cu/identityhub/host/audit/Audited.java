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
     * 目标标识所在的路径变量名，默认 {@code id}（多数管理端路径以 id 标识操作对象）。
     * 只能指向被操作对象自身的路径变量，MUST NOT 指向父级容器变量（如所属权限系统的
     * {@code systemId}）；显式写为空字符串表示本次操作无目标标识，如创建类操作在注解
     * 阶段尚不知道新对象标识。路径变量表无对应名时目标标识也为空。
     *
     * @return 参数名
     */
    String targetIdParam() default "id";
}
