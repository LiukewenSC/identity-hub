package com.cu.identityhub.kernel.login.domain;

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

    /** 目标应用插件实例 ID；来自授权上下文，无上下文不创建登录态。 */
    private String applicationPluginInstanceId;

    /** 目标应用名称，用于登录页展示。 */
    private String applicationName;

    /** 绑定的登录会话 ID（SS_ 前缀）；SSO 复用或登录完成时写入。 */
    private String bindSessionId;

    /** 当前已认证用户的数字 ID；第一步认证成功后写入，undo 时清空。 */
    private Long userId;

    /** 认证轮次：undo 时递增，用于使旧认证轨迹失效。 */
    private int authEpoch;

    /** 本登录态允许的第一步认证源业务标识白名单；list_first_authns 时写入。 */
    private List<String> requireStep1Authns;

    /** 第一步认证所选认证源的业务标识。 */
    private String step1AuthnSourceId;

    /** 是否需要第二步认证（2FA）；仅状态机内部置位，且不经 LoginSteps 暴露给前端。 */
    private boolean require2Fa;

    /**
     * 本次登录所属应用是否要求第二步认证的快照（登录态创建时从应用实例宿主记录读入）。
     * 用快照而非推进时实时查询，是因为应用开关在登录进行中被修改时只应影响新建登录，
     * 否则同一登录流程前半段与后半段可能适用不同策略而无法追溯。
     */
    private boolean requireSecondAuth;

    /** 本登录态允许的第二步认证源业务标识列表。 */
    private List<String> requireStep2Authns;

    /** 第二步认证所选认证源的业务标识。 */
    private String step2AuthnSourceId;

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

    public String getStep1AuthnSourceId() {
        return step1AuthnSourceId;
    }

    public void setStep1AuthnSourceId(String step1AuthnSourceId) {
        this.step1AuthnSourceId = step1AuthnSourceId;
    }

    public boolean isRequire2Fa() {
        return require2Fa;
    }

    public void setRequire2Fa(boolean require2Fa) {
        this.require2Fa = require2Fa;
    }

    public boolean isRequireSecondAuth() {
        return requireSecondAuth;
    }

    public void setRequireSecondAuth(boolean requireSecondAuth) {
        this.requireSecondAuth = requireSecondAuth;
    }

    public List<String> getRequireStep2Authns() {
        return requireStep2Authns;
    }

    public void setRequireStep2Authns(List<String> requireStep2Authns) {
        this.requireStep2Authns = requireStep2Authns;
    }

    public String getStep2AuthnSourceId() {
        return step2AuthnSourceId;
    }

    public void setStep2AuthnSourceId(String step2AuthnSourceId) {
        this.step2AuthnSourceId = step2AuthnSourceId;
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
