package com.cu.identityhub.crypto.internal.symmetric;

import com.cu.identityhub.crypto.CryptoErrors;
import com.cu.identityhub.crypto.CryptoException;
import com.cu.identityhub.crypto.internal.common.CryptoTokenFormat;
import com.cu.identityhub.crypto.internal.symmetric.algorithm.SymmetricAlgorithmProvider;
import com.cu.identityhub.crypto.internal.symmetric.algorithm.SymmetricAlgorithmRegistry;

import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * 对称加密配置化密钥环：按逻辑密钥名与版本解析密钥材料，支持多版本共存与失败关闭。
 *
 * <p>{@code required=true} 的逻辑密钥在构造时校验算法、active 版本与材料合法性，
 * 校验失败阻断启动；非 required 密钥允许缺失，首次使用时才解析并失败关闭。
 * 加密只取 active 版本；解密严格按信封 keyId 查找，绝不回退 active 或其它密钥。
 * 密钥材料长度按逻辑密钥所声明算法提供者的 {@code keyLengthBytes()} 校验，
 * 不同算法允许 16 或 32 字节材料。
 * 解析后的密钥材料只缓存在本对象内部，不暴露给调用方或日志。</p>
 *
 * @author kewen
 * @since 2026-12-30
 */
public final class SymmetricKeyRing {

    /** 逻辑密钥名到已校验配置的不可变映射。 */
    private final Map<String, KeySettings> settingsByName;

    /** 算法注册表，用于校验算法可用性与密钥长度。 */
    private final SymmetricAlgorithmRegistry algorithmRegistry;

    /** 已解析密钥材料缓存。 */
    private final ConcurrentMap<VersionKey, byte[]> resolvedMaterials = new ConcurrentHashMap<>();

    /**
     * 校验配置结构并对 required 密钥执行启动期校验。
     *
     * @param properties        密钥环配置属性
     * @param algorithmRegistry 算法注册表
     * @throws CryptoException 配置非法或 required 密钥不可用时抛出
     */
    public SymmetricKeyRing(SymmetricKeyProperties properties, SymmetricAlgorithmRegistry algorithmRegistry) {
        if (properties == null) {
            throw configInvalid("crypto properties are missing");
        }
        this.algorithmRegistry = algorithmRegistry;
        Map<String, KeySettings> configured = new LinkedHashMap<>();
        Map<String, SymmetricKeyProperties.KeyDefinition> source = properties.getKeys();
        if (source != null) {
            for (Map.Entry<String, SymmetricKeyProperties.KeyDefinition> entry : source.entrySet()) {
                String keyName = entry.getKey();
                SymmetricKeyProperties.KeyDefinition definition = entry.getValue();
                // 逻辑密钥名/算法/keyId 后续要进信封分段，配置时先按令牌字符集校验，
                // 避免配置能启动却拼不出合法信封、到首次加密才失败。
                if (!CryptoTokenFormat.isValidToken(keyName)) {
                    throw configInvalid("logical key name is invalid");
                }
                if (definition == null) {
                    throw configInvalid("logical key definition is missing");
                }
                String algorithm = definition.getAlgorithm();
                if (!CryptoTokenFormat.isValidToken(algorithm)) {
                    throw configInvalid("key algorithm is invalid");
                }
                String activeKeyId = definition.getActiveKeyId();
                if (!CryptoTokenFormat.isValidToken(activeKeyId)) {
                    throw configInvalid("active key id is invalid");
                }
                Map<String, String> materials = new LinkedHashMap<>();
                Map<String, String> sourceMaterials = definition.getMaterials();
                if (sourceMaterials != null) {
                    for (Map.Entry<String, String> materialEntry : sourceMaterials.entrySet()) {
                        if (!CryptoTokenFormat.isValidToken(materialEntry.getKey())) {
                            throw configInvalid("key version id is invalid");
                        }
                        String material = materialEntry.getValue();
                        // null 材料先归一成空串存下，统一延迟到 resolve 时按版本不可用失败关闭，
                        // 避免在配置装配阶段因空值半途中断而掩盖缺失位置。
                        materials.put(materialEntry.getKey(), material == null ? "" : material);
                    }
                }
                configured.put(keyName, new KeySettings(algorithm, activeKeyId,
                        definition.isRequired(), Map.copyOf(materials)));
            }
        }
        this.settingsByName = Map.copyOf(configured);
        for (Map.Entry<String, KeySettings> entry : settingsByName.entrySet()) {
            if (entry.getValue().required()) {
                // required 密钥必须在启动时完成校验，缺失或非法直接拒绝启动。
                resolve(entry.getKey(), entry.getValue().activeKeyId());
            }
        }
    }

    /**
     * 获取指定逻辑密钥的 active 版本材料，用于加密。
     *
     * @param keyName 逻辑密钥名
     * @return 解析后的密钥材料
     * @throws CryptoException 逻辑密钥或 active 版本不可用、材料非法时抛出
     */
    KeyMaterial activeKey(String keyName) {
        if (keyName == null) {
            throw keyUnavailable("logical key is not configured");
        }
        KeySettings settings = settingsByName.get(keyName);
        if (settings == null) {
            throw keyUnavailable("logical key is not configured");
        }
        return resolve(keyName, settings.activeKeyId());
    }

    /**
     * 按信封中的算法与 keyId 解析解密用密钥材料；不回退 active 版本。
     *
     * @param keyName   逻辑密钥名
     * @param keyId     信封携带的密钥版本标识
     * @param algorithm 信封携带的算法标识
     * @return 解析后的密钥材料
     * @throws CryptoException 逻辑密钥不存在、算法不匹配或版本不可用时抛出
     */
    KeyMaterial decryptKey(String keyName, String keyId, String algorithm) {
        if (keyName == null || keyId == null || algorithm == null) {
            throw keyUnavailable("logical key is not configured");
        }
        KeySettings settings = settingsByName.get(keyName);
        if (settings == null) {
            throw keyUnavailable("logical key is not configured");
        }
        // 信封算法与逻辑密钥配置不一致多半是跨配置或篡改，按不支持失败，
        // 绝不改用配置算法继续解密，以免掩盖错配并解出非预期明文。
        if (!settings.algorithm().equals(algorithm)) {
            throw new CryptoException(CryptoErrors.ALGORITHM_UNSUPPORTED,
                    "envelope algorithm does not match key configuration");
        }
        return resolve(keyName, keyId);
    }

    private KeyMaterial resolve(String keyName, String keyId) {
        KeySettings settings = settingsByName.get(keyName);
        if (settings == null) {
            throw keyUnavailable("logical key is not configured");
        }
        SymmetricAlgorithmProvider provider = algorithmRegistry.require(settings.algorithm());
        String materialText = settings.materials().get(keyId);
        if (materialText == null || materialText.isBlank()) {
            throw keyUnavailable("key version is unavailable");
        }
        VersionKey versionKey = new VersionKey(keyName, keyId);
        byte[] material = resolvedMaterials.get(versionKey);
        if (material == null) {
            byte[] decoded = decodeMaterial(materialText, provider.keyLengthBytes());
            // 两线程可能同时解析同一版本：putIfAbsent 的胜者生效，败者丢弃自己解析的副本，
            // 保证同一版本全局只有一个材料实例，避免后续比较语义漂移。
            byte[] existing = resolvedMaterials.putIfAbsent(versionKey, decoded);
            material = existing == null ? decoded : existing;
        }
        return new KeyMaterial(keyName, keyId, settings.algorithm(), material);
    }

    private byte[] decodeMaterial(String materialText, int expectedLengthBytes) {
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(materialText.trim());
        } catch (IllegalArgumentException e) {
            throw new CryptoException(CryptoErrors.KEY_INVALID, "key material is not valid base64");
        }
        if (decoded.length != expectedLengthBytes) {
            throw new CryptoException(CryptoErrors.KEY_INVALID, "key material length is invalid");
        }
        return decoded;
    }

    private static CryptoException keyUnavailable(String detail) {
        return new CryptoException(CryptoErrors.KEY_UNAVAILABLE, detail);
    }

    private static CryptoException configInvalid(String detail) {
        return new CryptoException(CryptoErrors.CONFIG_INVALID, detail);
    }

    /**
     * 单个逻辑密钥的不可变配置。
     *
     * @param algorithm   算法标识
     * @param activeKeyId 当前加密使用的版本标识
     * @param required    是否启动期强制校验
     * @param materials   版本标识到密钥材料文本的映射
     * @author kewen
     * @since 2026-12-30
     */
    private record KeySettings(String algorithm, String activeKeyId, boolean required,
                               Map<String, String> materials) {
    }

    /**
     * 逻辑密钥名与版本标识组成的缓存键。
     *
     * @param keyName 逻辑密钥名
     * @param keyId   版本标识
     * @author kewen
     * @since 2026-12-30
     */
    private record VersionKey(String keyName, String keyId) {
    }

    /**
     * 解析后的密钥材料，仅在 crypto-impl 内部传递。
     *
     * @param keyName   逻辑密钥名
     * @param keyId     版本标识
     * @param algorithm 算法标识
     * @param material  原始密钥材料字节
     * @author kewen
     * @since 2026-12-30
     */
    record KeyMaterial(String keyName, String keyId, String algorithm, byte[] material) {
    }
}
