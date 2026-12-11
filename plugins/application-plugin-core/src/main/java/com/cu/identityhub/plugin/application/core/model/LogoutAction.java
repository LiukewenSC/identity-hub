package com.cu.identityhub.plugin.application.core.model;

/**
 * 登出处置动作：插件校验登出请求后的结论，由宿主统一入口据此执行。
 *
 * @author kewen
 * @since 2026-12-12
 */
public enum LogoutAction {

    /** 立即终止当前登录会话，并按结论携带的回跳指令（如有）离场。 */
    TERMINATE,

    /** 先向用户确认是否登出 IdP，用户确认前不得终止会话。 */
    REQUIRE_CONFIRMATION
}
