package com.cu.identityhub.crypto.internal.hybrid;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 混合加密域配置属性：按逻辑密钥名选择混合加密使用的内容算法，不承载任何密钥材料。
 *
 * <p>绑定前缀为 {@code identity-hub.crypto.hybrid.keys.<keyName>.content-algorithm}；
 * 逻辑密钥名直接对应 {@code identity-hub.crypto.asymmetric.keys.<keyName>}，密钥对配置、
 * 多版本轮转与 required 校验完全复用非对称密钥环。内容算法缺省为 {@code AES_256_GCM}。</p>
 *
 * @author kewen
 * @since 2026-12-31
 */
@ConfigurationProperties(prefix = "identity-hub.crypto.hybrid")
public class HybridKeyProperties {

    /** 未配置内容算法时使用的默认对称认证加密算法。 */
    public static final String DEFAULT_CONTENT_ALGORITHM = "AES_256_GCM";

    /** 逻辑密钥名到混合配置的映射；键必须是非对称逻辑密钥名。 */
    private Map<String, KeyDefinition> keys = new LinkedHashMap<>();

    /**
     * 返回逻辑密钥混合配置映射。
     *
     * @return 逻辑密钥混合配置映射
     */
    public Map<String, KeyDefinition> getKeys() {
        return keys;
    }

    /**
     * 设置逻辑密钥混合配置映射。
     *
     * @param keys 逻辑密钥混合配置映射
     */
    public void setKeys(Map<String, KeyDefinition> keys) {
        this.keys = keys == null ? new LinkedHashMap<>() : keys;
    }

    /**
     * 解析指定逻辑密钥加密时使用的内容算法：未配置、缺失或空白时回退默认 {@code AES_256_GCM}。
     *
     * @param keyName 逻辑密钥名
     * @return 去空白后的显式内容算法或默认内容算法
     */
    public String contentAlgorithm(String keyName) {
        // 默认回退只决定新加密的正文算法：解密按信封自述的 contentAlgorithm 选提供者，
        // 故日后改默认不会让历史 ihh1 密文解不开，这也是此回退只放在加密侧解析的原因。
        if (keyName == null || keys == null) {
            return DEFAULT_CONTENT_ALGORITHM;
        }
        KeyDefinition definition = keys.get(keyName);
        if (definition == null || definition.getContentAlgorithm() == null
                || definition.getContentAlgorithm().isBlank()) {
            return DEFAULT_CONTENT_ALGORITHM;
        }
        return definition.getContentAlgorithm().trim();
    }

    /**
     * 单个逻辑密钥的混合加密配置：仅包含内容算法选择，不含密钥材料。
     *
     * @author kewen
     * @since 2026-12-31
     */
    public static class KeyDefinition {

        /** 混合加密正文使用的对称认证加密算法标识；缺省为 AES_256_GCM。 */
        private String contentAlgorithm;

        /**
         * 返回内容算法标识。
         *
         * @return 内容算法标识，可能为 null 或空白
         */
        public String getContentAlgorithm() {
            return contentAlgorithm;
        }

        /**
         * 设置内容算法标识。
         *
         * @param contentAlgorithm 内容算法标识
         */
        public void setContentAlgorithm(String contentAlgorithm) {
            this.contentAlgorithm = contentAlgorithm;
        }
    }
}
