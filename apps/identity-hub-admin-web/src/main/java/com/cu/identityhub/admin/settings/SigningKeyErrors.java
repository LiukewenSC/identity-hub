package com.cu.identityhub.admin.settings;

import com.cu.identityhub.core.exception.ErrorDefinition;

/**
 * 签名密钥管理的稳定错误定义。
 *
 * @author kewen
 * @since 2026-12-10
 */
public final class SigningKeyErrors {

    /** 插件未加载或未暴露密钥管理能力。 */
    public static final ErrorDefinition PLUGIN_NOT_FOUND =
            new ErrorDefinition("SIGNING_KEY_PLUGIN_NOT_FOUND", "Signing key plugin not found");

    /** 密钥不存在。 */
    public static final ErrorDefinition NOT_FOUND =
            new ErrorDefinition("SIGNING_KEY_NOT_FOUND", "Signing key not found");

    /** 并发更新冲突或密钥标识重复。 */
    public static final ErrorDefinition STATE_CONFLICT =
            new ErrorDefinition("SIGNING_KEY_STATE_CONFLICT", "Signing key state changed; retry");

    /** 当前状态不允许执行该操作。 */
    public static final ErrorDefinition OPERATION_NOT_ALLOWED =
            new ErrorDefinition("SIGNING_KEY_OPERATION_NOT_ALLOWED", "Signing key operation not allowed");

    /** 密钥集或材料损坏。 */
    public static final ErrorDefinition INVALID_STATE =
            new ErrorDefinition("SIGNING_KEY_INVALID_STATE", "Signing key state is invalid");

    /** 紧急轮转缺少原因。 */
    public static final ErrorDefinition REASON_REQUIRED =
            new ErrorDefinition("SIGNING_KEY_REASON_REQUIRED", "Emergency rotation reason is required");

    private SigningKeyErrors() {
    }
}
