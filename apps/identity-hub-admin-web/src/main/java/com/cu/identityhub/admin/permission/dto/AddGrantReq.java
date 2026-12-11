package com.cu.identityhub.admin.permission.dto;

import com.cu.identityhub.core.json.JsonLongString;

/**
 * 新增授权请求。
 *
 * @param functionId    功能 ID
 * @param operationCode 操作码；`*` 表示全部操作
 * @param subject       授权主体表达式
 * @param description   描述
 * @author kewen
 * @since 2026-12-10
 */
public record AddGrantReq(@JsonLongString Long functionId, String operationCode,
                          String subject, String description) {
}
