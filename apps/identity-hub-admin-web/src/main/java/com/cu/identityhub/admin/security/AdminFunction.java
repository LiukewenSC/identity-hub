package com.cu.identityhub.admin.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 管理端接口功能标注：声明本方法所需的 (功能 code, 操作码)，由功能判定拦截器在内置权限系统内校验。
 *
 * <p>一个接口方法必须恰好标注一次（会话与当前用户自身端点除外）；未标注按失败关闭处理。
 * 注解是接口到功能操作的唯一事实源，种子功能目录与守卫测试据此对齐。</p>
 *
 * @author kewen
 * @since 2026-12-15
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface AdminFunction {

    /**
     * 功能资源 code（能力域），须存在于内置权限系统种子目录。
     *
     * @return 功能 code
     */
    String function();

    /**
     * 操作码，须出现在该功能的操作目录中（如 read/create/update）。
     *
     * @return 操作码
     */
    String operation();
}
