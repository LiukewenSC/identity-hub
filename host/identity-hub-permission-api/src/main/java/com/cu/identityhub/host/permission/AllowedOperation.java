package com.cu.identityhub.host.permission;

/**
 * 用户被允许的一项操作。
 *
 * @param functionCode  功能 code
 * @param operationCode 操作码
 * @author kewen
 * @since 2026-12-10
 */
public record AllowedOperation(String functionCode, String operationCode) {
}
