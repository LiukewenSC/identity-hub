package com.cu.identityhub.admin.permission.dto;

import java.util.List;

/**
 * 修改功能资源请求；code 不可修改。
 *
 * @param name        展示名称
 * @param description 描述
 * @param operations  操作目录
 * @author kewen
 * @since 2026-12-10
 */
public record UpdateFunctionReq(String name, String description, List<FunctionOperationReq> operations) {
}
