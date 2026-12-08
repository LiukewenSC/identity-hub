package com.cu.sso.server.admin.user.dto;

/**
 * 切换用户锁定状态。
 *
 * @author kewen
 * @since 2026-12-08
 */
public record LockUserRequest(Boolean locked) {
}
