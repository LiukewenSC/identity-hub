package com.cu.identityhub.host.crypto.internal.signature.algorithm;

/**
 * 签名算法提供者解析后的密钥材料载体：必须包含公钥，私钥仅签名场景存在。
 *
 * <p>具体实现由各算法提供者持有私钥类型，不暴露原始密钥字节或可打印的密钥内容；
 * 本接口只用于密钥环判断材料是否具备签名能力。</p>
 *
 * @author kewen
 * @since 2026-12-31
 */
public interface SignatureKeyMaterial {

    /**
     * 判断该密钥材料是否包含签名私钥。
     *
     * @return 包含私钥返回 true；仅公钥验签材料返回 false
     */
    boolean hasPrivateKey();
}
