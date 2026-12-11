package com.cu.identityhub.kernel.login.web;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 登录态参数注解：标记控制器方法参数，由 LoginStateResolver 解析为 LoginState。
 *
 * @author kewen
 * @since 2026-09-25
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface LoginStateParam {
}
