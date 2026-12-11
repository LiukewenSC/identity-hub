package com.cu.identityhub.kernel.login.service;

import com.cu.identityhub.kernel.login.domain.LoginSteps;

/**
 * initLoginState 的内部结果对象。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class LoginInitResult {

    /** 新建登录态的 ID（LS_ 前缀）。 */
    private final String loginStateId;

    /** 创建后的步骤快照；命中已有会话时可能已推进到后续阶段。 */
    private final LoginSteps currentSteps;

    public LoginInitResult(String loginStateId, LoginSteps currentSteps) {
        this.loginStateId = loginStateId;
        this.currentSteps = currentSteps;
    }

    public String getLoginStateId() {
        return loginStateId;
    }

    public LoginSteps getCurrentSteps() {
        return currentSteps;
    }
}
