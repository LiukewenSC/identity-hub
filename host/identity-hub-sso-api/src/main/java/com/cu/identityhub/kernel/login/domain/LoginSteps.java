package com.cu.identityhub.kernel.login.domain;

/**
 * 当前登录步骤快照：由 LoginState 投影而来，作为 init_login_state、
 * query_steps 等接口的 currentSteps 返回给前端渲染。
 * 仅暴露渲染所需字段；require2Fa 等内部标记不在此列。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class LoginSteps {

    /** 当前登录阶段，前端据此决定渲染哪个步骤。 */
    private LoginStage stage;

    /** 登录流程类型，当前固定为 sso。 */
    private String loginFlow;

    /** 目标应用插件实例 ID。 */
    private String applicationPluginInstanceId;

    /** 目标应用名称，用于登录页展示。 */
    private String applicationName;

    /** 命中的已有登录会话 ID；为 null 表示尚未建立或复用会话。 */
    private String bindSessionId;

    /** 要求修改密码的原因，仅 WAIT_CHANGE_PASSWORD 阶段有值。 */
    private String requireSetPasswordReason;

    public LoginSteps() {
    }

    /** 从登录态投影出步骤快照。 */
    public static LoginSteps fromLoginState(LoginState state) {
        // 只投影前端渲染需要的字段，认证轨迹、白名单、过期时间等内部状态不外泄。
        LoginSteps steps = new LoginSteps();
        steps.setStage(state.getStage());
        steps.setLoginFlow(state.getLoginFlow());
        steps.setApplicationPluginInstanceId(state.getApplicationPluginInstanceId());
        steps.setApplicationName(state.getApplicationName());
        steps.setBindSessionId(state.getBindSessionId());
        steps.setRequireSetPasswordReason(state.getRequireSetPasswordReason());
        return steps;
    }

    public LoginStage getStage() {
        return stage;
    }

    public void setStage(LoginStage stage) {
        this.stage = stage;
    }

    public String getLoginFlow() {
        return loginFlow;
    }

    public void setLoginFlow(String loginFlow) {
        this.loginFlow = loginFlow;
    }

    public String getApplicationPluginInstanceId() {
        return applicationPluginInstanceId;
    }

    public void setApplicationPluginInstanceId(String applicationPluginInstanceId) {
        this.applicationPluginInstanceId = applicationPluginInstanceId;
    }

    public String getApplicationName() {
        return applicationName;
    }

    public void setApplicationName(String applicationName) {
        this.applicationName = applicationName;
    }

    public String getBindSessionId() {
        return bindSessionId;
    }

    public void setBindSessionId(String bindSessionId) {
        this.bindSessionId = bindSessionId;
    }

    public String getRequireSetPasswordReason() {
        return requireSetPasswordReason;
    }

    public void setRequireSetPasswordReason(String requireSetPasswordReason) {
        this.requireSetPasswordReason = requireSetPasswordReason;
    }
}
