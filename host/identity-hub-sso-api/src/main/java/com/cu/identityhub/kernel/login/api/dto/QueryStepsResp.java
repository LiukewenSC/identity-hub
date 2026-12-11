package com.cu.identityhub.kernel.login.api.dto;

import com.cu.identityhub.kernel.login.domain.LoginSteps;

/**
 * 查询登录步骤的响应。
 *
 * @param currentSteps 当前流程步骤
 * @author kewen
 * @since 2026-09-25
 */
public record QueryStepsResp(LoginSteps currentSteps) {
}
