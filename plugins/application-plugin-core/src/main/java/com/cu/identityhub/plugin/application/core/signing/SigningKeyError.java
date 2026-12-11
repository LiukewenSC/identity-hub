package com.cu.identityhub.plugin.application.core.signing;

/**
 * 签名密钥契约的稳定错误分类，由应用插件抛出并由宿主映射为对外错误码。
 *
 * @author kewen
 * @since 2026-12-10
 */
public enum SigningKeyError {

    /** 指定密钥不存在。 */
    NOT_FOUND("SIGNING_KEY_NOT_FOUND"),

    /** 并发更新冲突或密钥标识重复。 */
    STATE_CONFLICT("SIGNING_KEY_STATE_CONFLICT"),

    /** 当前状态不允许执行该操作。 */
    OPERATION_NOT_ALLOWED("SIGNING_KEY_OPERATION_NOT_ALLOWED"),

    /** 密钥集或密钥材料损坏。 */
    INVALID_STATE("SIGNING_KEY_INVALID_STATE");

    /** 稳定错误码。 */
    private final String code;

    SigningKeyError(String code) {
        this.code = code;
    }

    /**
     * 返回稳定错误码。
     *
     * @return 错误码
     */
    public String code() {
        return code;
    }
}
