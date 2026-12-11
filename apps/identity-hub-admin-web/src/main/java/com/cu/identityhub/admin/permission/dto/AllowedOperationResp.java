package com.cu.identityhub.admin.permission.dto;

/**
 * 用户允许操作响应项。
 *
 * @param functionCode 功能 code
 * @param operationCode 操作码
 * @author kewen
 * @since 2026-12-10
 */
public record AllowedOperationResp(String functionCode, String operationCode) {
}
