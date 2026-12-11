package com.cu.identityhub.kernel.login.service;

import com.cu.identityhub.kernel.login.domain.LoginSteps;

/**
 * 完成第一步认证的响应：最新步骤快照与绑定/补全标记。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class FinishAuthResult {

    /** 完成认证后的步骤快照。 */
    private LoginSteps currentSteps;

    /** 是否需要绑定账号；当前实现固定 false，属预留字段。 */
    private boolean needBind;

    /** 是否需要补全信息；当前实现固定 false，属预留字段。 */
    private boolean needComplement;

    /** 认证跳转地址；当前实现固定 null，属预留字段。 */
    private String redirectUri;

    public FinishAuthResult() {
    }

    public FinishAuthResult(LoginSteps currentSteps, boolean needBind, boolean needComplement, String redirectUri) {
        this.currentSteps = currentSteps;
        this.needBind = needBind;
        this.needComplement = needComplement;
        this.redirectUri = redirectUri;
    }

    public LoginSteps getCurrentSteps() {
        return currentSteps;
    }

    public void setCurrentSteps(LoginSteps currentSteps) {
        this.currentSteps = currentSteps;
    }

    public boolean isNeedBind() {
        return needBind;
    }

    public void setNeedBind(boolean needBind) {
        this.needBind = needBind;
    }

    public boolean isNeedComplement() {
        return needComplement;
    }

    public void setNeedComplement(boolean needComplement) {
        this.needComplement = needComplement;
    }

    public String getRedirectUri() {
        return redirectUri;
    }

    public void setRedirectUri(String redirectUri) {
        this.redirectUri = redirectUri;
    }
}
