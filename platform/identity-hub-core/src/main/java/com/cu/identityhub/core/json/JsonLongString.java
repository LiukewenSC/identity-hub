package com.cu.identityhub.core.json;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记在 JSON 边界需要以字符串形式传输的 long/Long 字段。
 *
 * <p>主要用于雪花主键等超过 JavaScript 安全整数范围的值，
 * 避免前端解析 JSON 时丢失精度。</p>
 *
 * @author kewen
 * @since 2026-12-09
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.RECORD_COMPONENT, ElementType.METHOD})
public @interface JsonLongString {
}
