package com.cu.identityhub.kernel.login.api.dto;

import com.cu.identityhub.kernel.login.domain.LoginSteps;

/**
 * 初始化登录态的响应。
 *
 * @param loginStateId  新登录态 ID，LS_ 前缀
 * @param currentSteps  当前流程步骤（登录刚开始时三个会话时序数值的初始阶段）
 * @author kewen
 * @since 2026-09-25
 */
public record InitLoginStateResp(String loginStateId, LoginSteps currentSteps) {
}
