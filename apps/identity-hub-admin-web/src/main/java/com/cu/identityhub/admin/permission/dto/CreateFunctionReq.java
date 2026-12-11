package com.cu.identityhub.admin.permission.dto;

import java.util.List;

/**
 * 创建功能资源请求。
 *
 * @param code        功能 code
 * @param name        展示名称
 * @param description 描述
 * @param operations  操作目录
 * @author kewen
 * @since 2026-12-10
 */
public record CreateFunctionReq(String code, String name, String description,
                                List<FunctionOperationReq> operations) {
}
