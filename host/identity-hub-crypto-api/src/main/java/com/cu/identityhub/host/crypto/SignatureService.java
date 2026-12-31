package com.cu.identityhub.host.crypto;

/**
 * 宿主统一非对称文本签名验签契约：调用方按逻辑密钥名以 active 私钥签名、以保留版本公钥验签字符串，
 * 签名为独立自描述信封。
 *
 * <p>实现负责签名信封编解码、算法分发与密钥对解析；调用方不感知算法、密钥版本与签名载荷布局。
 * 本契约只提供自有系统调用的非对称文本签名/验签，不包含前端浏览器持私钥签名、加解密、混合加密、
 * KEM、HTTP/MQ 签名原文规范化、防重放或外部协议互通。业务语义错误由调用方将 {@link CryptoException}
 * 映射为各自稳定的业务错误。</p>
 *
 * @author kewen
 * @since 2026-12-31
 */
public interface SignatureService {

    /**
     * 使用指定逻辑密钥 active 版本私钥签名 UTF-8 文本。
     *
     * @param keyName   逻辑密钥名
     * @param plaintext 非空明文
     * @return 自描述非对称签名信封
     * @throws CryptoException 密钥缺失/非法、算法不支持、明文为空或签名失败时抛出
     */
    String signText(String keyName, String plaintext);

    /**
     * 使用指定逻辑密钥的保留版本公钥验证非对称签名信封。
     *
     * @param keyName   调用方期望的逻辑密钥名
     * @param plaintext 原始 UTF-8 文本
     * @param signature 非对称签名信封
     * @throws CryptoException 信封非法、密钥缺失/非法、算法不支持或验签失败时抛出
     */
    void verifyText(String keyName, String plaintext, String signature);
}
