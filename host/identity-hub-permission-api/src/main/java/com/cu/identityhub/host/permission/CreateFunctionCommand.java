package com.cu.identityhub.host.permission;

import java.util.List;

/**
 * 创建功能资源命令。
 *
 * @param code        功能 code
 * @param name        展示名称
 * @param description 描述
 * @param operations  操作目录
 * @author kewen
 * @since 2026-12-10
 */
public record CreateFunctionCommand(String code, String name, String description,
                                    List<FunctionOperation> operations) {
}
