package com.cu.identityhub.admin.permission.dto;

/**
 * 功能操作目录请求项。
 *
 * @param code     操作码
 * @param name     展示名称
 * @param endpoint 可选的接口匹配地址
 * @author kewen
 * @since 2026-12-10
 */
public record FunctionOperationReq(String code, String name, String endpoint) {
}
