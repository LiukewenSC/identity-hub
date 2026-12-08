package com.cu.sso.user.directory;

import java.util.List;

/**
 * 用户分页结果。
 *
 * @author kewen
 * @since 2026-12-08
 */
public record UserPage(
        List<UserSummary> items,
        long total,
        int page,
        int size) {
}
