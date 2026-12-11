package com.cu.identityhub.admin.user.dto;

import java.util.List;

/**
 * 用户分页响应。
 *
 * @param items 列表项
 * @param total 总数
 * @param page  页码
 * @param size  每页大小
 * @author kewen
 * @since 2026-12-10
 */
public record UserPageResp(List<UserSummaryResp> items, int total, int page, int size) {
}
