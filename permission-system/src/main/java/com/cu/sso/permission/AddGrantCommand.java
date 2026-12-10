package com.cu.sso.permission;

import com.cu.sso.core.json.JsonLongString;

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
