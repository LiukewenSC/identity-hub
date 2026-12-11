package com.cu.identityhub.plugin.application.core.signing;

/**
 * 签名密钥契约异常：携带稳定错误分类与归一化消息，消息不得包含私钥材料。
 *
 * @author kewen
 * @since 2026-12-10
 */
public class SigningKeyException extends RuntimeException {

    /** 稳定错误分类。 */
    private final SigningKeyError error;

    /**
     * 构造签名密钥异常。
     *
     * @param error 稳定错误分类
     * @param message 归一化消息，不得包含私钥材料
     */
    public SigningKeyException(SigningKeyError error, String message) {
        super(message);
        this.error = error;
    }

    /**
     * 返回稳定错误分类。
     *
     * @return 错误分类
     */
    public SigningKeyError getError() {
        return error;
    }
}
