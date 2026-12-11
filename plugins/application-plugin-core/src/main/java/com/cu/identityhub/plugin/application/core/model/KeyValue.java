package com.cu.identityhub.plugin.application.core.model;

/**
 * 通用键值对：承载授权请求与 CSRD 的 query/form 参数。
 *
 * @param key   参数名
 * @param value 参数值
 * @author kewen
 * @since 2026-12-07
 */
public record KeyValue(String key, String value) {
}
