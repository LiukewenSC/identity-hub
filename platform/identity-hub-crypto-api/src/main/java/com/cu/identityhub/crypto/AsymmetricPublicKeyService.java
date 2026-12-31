package com.cu.identityhub.crypto;

/**
 * 宿主非对称公钥只读导出契约：调用方按逻辑密钥名获取 active 版本的公钥与元数据，
 * 用于浏览器或外部客户端按 {@code iha1} 信封格式构造密文。
 *
 * <p>本契约只公开公钥与匹配元数据，不暴露私钥、不提供解密或签名能力；
 * 公钥导出不改变既有加密、解密、算法分发与密钥版本轮转语义。业务语义错误由调用方将
 * {@link CryptoException} 映射为各自稳定的业务错误。</p>
 *
 * @author kewen
 * @since 2026-12-31
 */
public interface AsymmetricPublicKeyService {

    /**
     * 获取指定逻辑密钥 active 版本的公钥视图。
     *
     * @param keyName 逻辑密钥名
     * @return active 版本公钥与元数据
     * @throws CryptoException 逻辑密钥缺失、active 版本不可用、算法不支持或材料非法时抛出
     */
    ActivePublicKey activePublicKey(String keyName);
}
