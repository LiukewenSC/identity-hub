package com.cu.identityhub.host.crypto.internal.signature;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 签名域配置属性：按逻辑密钥名配置算法、可选 active 版本、是否必填与各版本密钥材料。
 *
 * <p>绑定前缀为 {@code identity-hub.crypto.signature.keys.<keyName>}；公钥为 X.509
 * SubjectPublicKeyInfo DER 的 Base64 编码，私钥为 PKCS#8 DER 的 Base64 编码且仅签名时需要；
 * 该配置对象不输出内容到日志，也不提供可打印密钥材料的 toString。</p>
 *
 * @author kewen
 * @since 2026-12-31
 */
@ConfigurationProperties(prefix = "identity-hub.crypto.signature")
public class SignatureKeyProperties {

    /** 逻辑密钥名到签名密钥配置的映射。 */
    private Map<String, KeyDefinition> keys = new LinkedHashMap<>();

    /**
     * 返回逻辑密钥配置映射。
     *
     * @return 逻辑密钥配置映射
     */
    public Map<String, KeyDefinition> getKeys() {
        return keys;
    }

    /**
     * 设置逻辑密钥配置映射。
     *
     * @param keys 逻辑密钥配置映射
     */
    public void setKeys(Map<String, KeyDefinition> keys) {
        this.keys = keys == null ? new LinkedHashMap<>() : keys;
    }

    /**
     * 单个签名逻辑密钥的配置定义。
     *
     * @author kewen
     * @since 2026-12-31
     */
    public static class KeyDefinition {

        /** 算法标识，如 RSA_PSS_SHA256、SM2_SM3。 */
        private String algorithm;

        /** 当前用于签名的密钥版本标识；纯验签可省略。 */
        private String activeKeyId;

        /** 是否在应用启动时强制校验该密钥；缺省 false。 */
        private boolean required;

        /** 密钥版本标识到密钥材料的映射。 */
        private Map<String, KeyMaterial> materials = new LinkedHashMap<>();

        /**
         * 返回算法标识。
         *
         * @return 算法标识
         */
        public String getAlgorithm() {
            return algorithm;
        }

        /**
         * 设置算法标识。
         *
         * @param algorithm 算法标识
         */
        public void setAlgorithm(String algorithm) {
            this.algorithm = algorithm;
        }

        /**
         * 返回 active 密钥版本标识。
         *
         * @return active 密钥版本标识；未配置签名时可能为 null
         */
        public String getActiveKeyId() {
            return activeKeyId;
        }

        /**
         * 设置 active 密钥版本标识。
         *
         * @param activeKeyId active 密钥版本标识
         */
        public void setActiveKeyId(String activeKeyId) {
            this.activeKeyId = activeKeyId;
        }

        /**
         * 返回是否在启动时强制校验。
         *
         * @return required 标记
         */
        public boolean isRequired() {
            return required;
        }

        /**
         * 设置是否在启动时强制校验。
         *
         * @param required required 标记
         */
        public void setRequired(boolean required) {
            this.required = required;
        }

        /**
         * 返回密钥版本材料映射。
         *
         * @return 密钥版本材料映射
         */
        public Map<String, KeyMaterial> getMaterials() {
            return materials;
        }

        /**
         * 设置密钥版本材料映射。
         *
         * @param materials 密钥版本材料映射
         */
        public void setMaterials(Map<String, KeyMaterial> materials) {
            this.materials = materials == null ? new LinkedHashMap<>() : materials;
        }
    }

    /**
     * 单个密钥版本的签名密钥材料：公钥必填，私钥仅签名时需要。
     *
     * @author kewen
     * @since 2026-12-31
     */
    public static class KeyMaterial {

        /** PKCS#8 DER 编码私钥的 Base64 文本；纯验签时可空。 */
        private String privateKey;

        /** X.509 SubjectPublicKeyInfo DER 编码公钥的 Base64 文本。 */
        private String publicKey;

        /**
         * 返回私钥材料文本。
         *
         * @return 私钥 Base64 文本
         */
        public String getPrivateKey() {
            return privateKey;
        }

        /**
         * 设置私钥材料文本。
         *
         * @param privateKey 私钥 Base64 文本
         */
        public void setPrivateKey(String privateKey) {
            this.privateKey = privateKey;
        }

        /**
         * 返回公钥材料文本。
         *
         * @return 公钥 Base64 文本
         */
        public String getPublicKey() {
            return publicKey;
        }

        /**
         * 设置公钥材料文本。
         *
         * @param publicKey 公钥 Base64 文本
         */
        public void setPublicKey(String publicKey) {
            this.publicKey = publicKey;
        }
    }
}
