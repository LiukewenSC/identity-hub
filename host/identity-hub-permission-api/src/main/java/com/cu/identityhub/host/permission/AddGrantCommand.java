package com.cu.identityhub.host.permission;

import com.cu.identityhub.core.json.JsonLongString;

/**
 * 新增功能授权命令。
 *
 * @param functionId    功能 ID
 * @param operationCode 操作码；`*` 表示全部操作
 * @param subject       主体表达式
 * @param description   描述
 * @author kewen
 * @since 2026-12-10
 */
public record AddGrantCommand(@JsonLongString Long functionId, String operationCode,
                              String subject, String description) {
}
