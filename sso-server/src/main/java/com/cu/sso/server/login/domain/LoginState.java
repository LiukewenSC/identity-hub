package com.cu.sso.server.login.domain;

import java.util.List;

/**
 * 一次登录流程的状态聚合：由 init_login_state 创建，串联第一步认证、
 * 可选的 2FA 与改密、会话建立与结果获取，最终在 fetch_result 一次性消费。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class LoginState {

    /** 登录态 ID，格式 LS_ + 32 位无连字符 UUID，贯穿一次登录流程。 */
    private String loginStateId;

    /** 当前登录阶段，由 LoginFlowEngine 推进。 */
    private LoginStage stage;

    /** 登录流程类型；initLoginState 固定写入 sso。 */
    private String loginFlow;

    /** 目标应用插件实例 ID；来自 sp_code 载荷，未携带时使用默认应用。 */
    private String applicationPluginInstanceId;

    /** 目标应用名称，用于登录页展示。 */
    private String applicationName;

    /** 绑定的登录会话 ID（SS_ 前缀）；SSO 复用或登录完成时写入。 */
    private String bindSessionId;

    /** 当前已认证用户的数字 ID；第一步认证成功后写入，undo 时清空。 */
    private Long userId;

    /** 认证轮次：undo 时递增，用于使旧认证轨迹失效。 */
    private int authEpoch;

    /** 本登录态允许的第一步认证源 UUID 白名单；list_first_authns 时写入。 */
    private List<String> requireStep1Authns;

    /** 第一步认证所选认证源的 UUID。 */
    private String step1AuthnSourceUuid;

    /** 是否需要第二步认证（2FA）；仅状态机内部置位，Demo 恒为 false，且不经 LoginSteps 暴露给前端。 */
    private boolean require2Fa;

    /** 本登录态允许的第二步认证源 UUID 列表。 */
    private List<String> requireStep2Authns;

    /** 第二步认证所选认证源的 UUID。 */
    private String step2AuthnSourceUuid;

    /** 是否需要强制修改密码；Demo 恒为 false。 */
    private boolean requireSetPassword;

    /** 强制修改密码的原因；经 LoginSteps 暴露给前端展示。 */
    private String requireSetPasswordReason;

    /** SP 原始请求载荷的 JSON（SpCodePayload 序列化）；fetch_result 时反序列化以生成 CSRD。 */
    private String spCodePayload;

    /** 是否需要应用权限校验；init 时恒置 true 且全仓无读取方，属预留字段。 */
    private boolean checkApplicationPermission;

    /** 创建时间（epoch 秒）。 */
    private long createdAt;

    /** 过期时间（epoch 秒），由 AppProperties.loginStateTtlSeconds 计算。 */
    private long expiresAt;

    public LoginState() {
    }

    public String getLoginStateId() {
        return loginStateId;
    }

    public void setLoginStateId(String loginStateId) {
        this.loginStateId = loginStateId;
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

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public int getAuthEpoch() {
        return authEpoch;
    }

    public void setAuthEpoch(int authEpoch) {
        this.authEpoch = authEpoch;
    }

    public List<String> getRequireStep1Authns() {
        return requireStep1Authns;
    }

    public void setRequireStep1Authns(List<String> requireStep1Authns) {
        this.requireStep1Authns = requireStep1Authns;
    }

    public String getStep1AuthnSourceUuid() {
        return step1AuthnSourceUuid;
    }

    public void setStep1AuthnSourceUuid(String step1AuthnSourceUuid) {
        this.step1AuthnSourceUuid = step1AuthnSourceUuid;
    }

    public boolean isRequire2Fa() {
        return require2Fa;
    }

    public void setRequire2Fa(boolean require2Fa) {
        this.require2Fa = require2Fa;
    }

    public List<String> getRequireStep2Authns() {
        return requireStep2Authns;
    }

    public void setRequireStep2Authns(List<String> requireStep2Authns) {
        this.requireStep2Authns = requireStep2Authns;
    }

    public String getStep2AuthnSourceUuid() {
        return step2AuthnSourceUuid;
    }

    public void setStep2AuthnSourceUuid(String step2AuthnSourceUuid) {
        this.step2AuthnSourceUuid = step2AuthnSourceUuid;
    }

    public boolean isRequireSetPassword() {
        return requireSetPassword;
    }

    public void setRequireSetPassword(boolean requireSetPassword) {
        this.requireSetPassword = requireSetPassword;
    }

    public String getRequireSetPasswordReason() {
        return requireSetPasswordReason;
    }

    public void setRequireSetPasswordReason(String requireSetPasswordReason) {
        this.requireSetPasswordReason = requireSetPasswordReason;
    }

    public String getSpCodePayload() {
        return spCodePayload;
    }

    public void setSpCodePayload(String spCodePayload) {
        this.spCodePayload = spCodePayload;
    }

    public boolean isCheckApplicationPermission() {
        return checkApplicationPermission;
    }

    public void setCheckApplicationPermission(boolean checkApplicationPermission) {
        this.checkApplicationPermission = checkApplicationPermission;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }

    public long getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(long expiresAt) {
        this.expiresAt = expiresAt;
    }
}
