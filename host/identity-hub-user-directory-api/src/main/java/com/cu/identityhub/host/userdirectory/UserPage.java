package com.cu.identityhub.host.userdirectory;

import com.cu.identityhub.core.json.JsonLongString;

import java.util.List;

/**
 * 用户分页结果。
 *
 * @author kewen
 * @since 2026-12-08
 */
public record UserPage(
        List<UserSummary> items,
        int total,
        int page,
        int size) {
}
