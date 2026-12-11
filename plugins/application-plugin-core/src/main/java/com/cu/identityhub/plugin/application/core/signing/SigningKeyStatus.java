package com.cu.identityhub.plugin.application.core.signing;

/**
 * 签名密钥状态：NEXT 已发布未签名，ACTIVE 唯一签名密钥，RETIRED 停止签名但继续发布，
 * DISABLED 不再发布且不可签名，DESTROYED 私钥已删除。
 *
 * @author kewen
 * @since 2026-12-10
 */
public enum SigningKeyStatus {

    /** 已生成并发布公钥，但尚未用于签名。 */
    NEXT,

    /** 当前唯一用于新签名的密钥。 */
    ACTIVE,

    /** 已停止签名，但公钥继续发布用于验签。 */
    RETIRED,

    /** 已从发布中移除，不可签名；私钥材料保留。 */
    DISABLED,

    /** 私钥材料已删除，不可恢复。 */
    DESTROYED;

    /**
     * 是否应该发布公钥。
     *
     * @return NEXT、ACTIVE、RETIRED 返回 true
     */
    public boolean published() {
        return this == NEXT || this == ACTIVE || this == RETIRED;
    }

    /**
     * 是否用于新签名。
     *
     * @return 仅 ACTIVE 返回 true
     */
    public boolean signing() {
        return this == ACTIVE;
    }
}
