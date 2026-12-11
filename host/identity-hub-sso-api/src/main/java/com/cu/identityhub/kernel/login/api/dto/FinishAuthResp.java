package com.cu.identityhub.kernel.login.api.dto;

import com.cu.identityhub.kernel.login.domain.LoginSteps;

/**
 * 完成第一步认证的响应：最新步骤快照与绑定/补全标记。
 *
 * @param currentSteps   完成认证后的步骤快照
 * @param needBind       是否需要绑定账号；当前实现固定 false，属预留字段
 * @param needComplement 是否需要补全信息；当前实现固定 false，属预留字段
 * @param redirectUri    认证跳转地址；当前实现固定 null，属预留字段
 * @author kewen
 * @since 2026-09-25
 */
public record FinishAuthResp(LoginSteps currentSteps, boolean needBind, boolean needComplement, String redirectUri) {
}
