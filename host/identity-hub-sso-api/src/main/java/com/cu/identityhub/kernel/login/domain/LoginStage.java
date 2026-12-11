package com.cu.identityhub.kernel.login.domain;

/**
 * 登录流程阶段状态机：阶段按声明顺序线性推进（next() 依赖 ordinal），
 * 依次为第一步认证、第二步认证、修改密码、登录完成、流程结束。
 *
 * @author kewen
 * @since 2026-09-25
 */
public enum LoginStage {
    /** 等待第一步认证（如密码认证）。 */
    WAIT_STEP1_AUTHN,
    /** 等待第二步认证（2FA）；由 LoginFlowEngine 按需进入，否则跳过。 */
    WAIT_STEP2_AUTHN,
    /** 等待用户修改密码；由 LoginFlowEngine 按需进入，否则跳过。 */
    WAIT_CHANGE_PASSWORD,
    /** 登录完成：LoginFlowEngine 在此创建或复用登录会话并写入会话 cookie。 */
    LOGIN_COMPLETE,
    /** 流程结束：登录态已被 fetch_result 一次性消费，不能再次推进。 */
    FINISHED;

    /** 返回声明顺序中的下一个阶段；FINISHED 为终态，重复调用仍返回 FINISHED。 */
    public static LoginStage next(LoginStage current) {
        if (current == FINISHED) {
            return FINISHED;
        }
        // ordinal 与枚举声明顺序一致，因此下一步就是数组中的后一个元素。
        int nextOrd = current.ordinal() + 1;
        if (nextOrd >= values().length) {
            return LOGIN_COMPLETE;
        }
        return values()[nextOrd];
    }

    /** 是否为 LOGIN_COMPLETE：登录会话已建立，可进入结果获取。 */
    public static boolean isComplete(LoginStage stage) {
        return stage == LOGIN_COMPLETE;
    }

    /** 是否为 FINISHED：一次性消费已完成，不可再推进或操作。 */
    public static boolean isFinal(LoginStage stage) {
        return stage == FINISHED;
    }
}
