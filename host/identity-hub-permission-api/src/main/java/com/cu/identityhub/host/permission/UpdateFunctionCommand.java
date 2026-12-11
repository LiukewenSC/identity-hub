package com.cu.identityhub.host.permission;

import java.util.List;

/**
 * 修改功能资源命令；code 不可修改。
 *
 * @param name        展示名称
 * @param description 描述
 * @param operations  操作目录
 * @author kewen
 * @since 2026-12-10
 */
public record UpdateFunctionCommand(String name, String description, List<FunctionOperation> operations) {
}
