package com.cu.identityhub.host.crypto.internal.signature.algorithm;

import com.cu.identityhub.host.crypto.CryptoException;

/**
 * 非对称签名算法提供者扩展点：按算法标识注册到 {@link SignatureAlgorithmRegistry}，
 * 负责密钥材料解析与匹配校验，以及原始签名字节签署与验签，不感知逻辑密钥名、签名信封与密钥环。
 *
 * <p>实现必须对私钥、原文与签名保持静默，失败时抛出固定安全 detail 的 {@link CryptoException}；
 * 不把信封格式或协议语义写入 provider，自定义算法通过注册新 provider Bean 接入。</p>
 *
 * @author kewen
 * @since 2026-12-31
 */
public interface SignatureAlgorithmProvider {

    /**
     * 返回算法标识（写入签名信封第二段）。
     *
     * @return 算法标识
     */
    String algorithmId();

    /**
     * 解析并校验签名密钥材料：公钥必填，私钥可选；同时存在时公私钥必须匹配。
     *
     * @param privateKeyDer PKCS#8 DER 私钥字节；纯验签时为 null
     * @param publicKeyDer  X.509 SubjectPublicKeyInfo DER 公钥字节
     * @return 已解析的签名密钥材料
     * @throws CryptoException 密钥材料缺失、非法、强度不足、算法不匹配或公私钥不匹配时抛出
     */
    SignatureKeyMaterial parseKeyMaterial(byte[] privateKeyDer, byte[] publicKeyDer);

    /**
     * 使用私钥对待签字节签名。
     *
     * @param keyMaterial 包含私钥的已解析密钥材料
     * @param signedBytes 已完成域分隔的待签字节
     * @return 签名字节
     * @throws CryptoException 密钥缺失/非法、签名字节为空或签名运算失败时抛出
     */
    byte[] sign(SignatureKeyMaterial keyMaterial, byte[] signedBytes);

    /**
     * 使用公钥验证签名字节。
     *
     * @param keyMaterial   包含公钥的已解析密钥材料
     * @param signedBytes   已完成域分隔的待签字节
     * @param signature     原始签名字节
     * @throws CryptoException 密钥非法、签名格式非法或验签失败时抛出
     */
    void verify(SignatureKeyMaterial keyMaterial, byte[] signedBytes, byte[] signature);
}
