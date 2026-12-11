package com.cu.identityhub.host.permission;

/**
 * 功能操作目录项。
 *
 * @param code     操作码
 * @param name     展示名称
 * @param endpoint 可选宿主匹配地址
 * @author kewen
 * @since 2026-12-10
 */
public record FunctionOperation(String code, String name, String endpoint) {
}
