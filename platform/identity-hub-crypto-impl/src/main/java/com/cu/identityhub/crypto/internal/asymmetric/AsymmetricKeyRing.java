package com.cu.identityhub.crypto.internal.asymmetric;

import com.cu.identityhub.crypto.ActivePublicKey;
import com.cu.identityhub.crypto.CryptoErrors;
import com.cu.identityhub.crypto.CryptoException;
import com.cu.identityhub.crypto.internal.asymmetric.algorithm.AsymmetricAlgorithmProvider;
import com.cu.identityhub.crypto.internal.asymmetric.algorithm.AsymmetricAlgorithmRegistry;
import com.cu.identityhub.crypto.internal.asymmetric.algorithm.AsymmetricKeyPair;
import com.cu.identityhub.crypto.internal.common.CryptoTokenFormat;

import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * 非对称加密配置化密钥环：按逻辑密钥名与版本解析密钥对，支持多版本共存与失败关闭。
 *
 * <p>{@code required=true} 的逻辑密钥在构造时校验算法、active 版本与密钥对材料合法性，
 * 校验失败阻断启动；非 required 密钥允许缺失，首次使用时才解析并失败关闭。
 * 加密只取 active 版本；解密严格按信封 keyId 查找，绝不回退 active 或其它密钥。
 * 密钥材料按算法提供者解析并校验公私钥匹配，解析结果只缓存在本对象内部，不暴露给调用方或日志。</p>
 *
 * @author kewen
 * @since 2026-12-31
 */
public final class AsymmetricKeyRing {

    /** 逻辑密钥名到已校验配置的不可变映射。 */
    private final Map<String, KeySettings> settingsByName;

    /** 算法注册表，用于校验算法可用性与调用密钥材料解析。 */
    private final AsymmetricAlgorithmRegistry algorithmRegistry;

    /** 已解析密钥对缓存。 */
    private final ConcurrentMap<VersionKey, AsymmetricKeyPair> resolvedKeyPairs = new ConcurrentHashMap<>();

    /**
     * 校验配置结构并对 required 密钥执行启动期校验。
     *
     * @param properties        非对称密钥环配置属性
     * @param algorithmRegistry 非对称算法注册表
     * @throws CryptoException 配置非法或 required 密钥不可用时抛出
     */
    public AsymmetricKeyRing(AsymmetricKeyProperties properties, AsymmetricAlgorithmRegistry algorithmRegistry) {
        if (properties == null) {
            throw configInvalid("crypto properties are missing");
        }
        this.algorithmRegistry = algorithmRegistry;
        Map<String, KeySettings> configured = new LinkedHashMap<>();
        Map<String, AsymmetricKeyProperties.KeyDefinition> source = properties.getKeys();
        if (source != null) {
            for (Map.Entry<String, AsymmetricKeyProperties.KeyDefinition> entry : source.entrySet()) {
                String keyName = entry.getKey();
                AsymmetricKeyProperties.KeyDefinition definition = entry.getValue();
                // 逻辑密钥名/算法/keyId 都要进 iha1 信封分段，配置期先按令牌字符集校验，
                // 避免配置能启动却拼不出合法信封、拖到首次加解密才暴露。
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
                Map<String, KeyMaterial> materials = new LinkedHashMap<>();
                Map<String, AsymmetricKeyProperties.KeyMaterial> sourceMaterials = definition.getMaterials();
                if (sourceMaterials != null) {
                    for (Map.Entry<String, AsymmetricKeyProperties.KeyMaterial> materialEntry
                            : sourceMaterials.entrySet()) {
                        if (!CryptoTokenFormat.isValidToken(materialEntry.getKey())) {
                            throw configInvalid("key version id is invalid");
                        }
                        AsymmetricKeyProperties.KeyMaterial material = materialEntry.getValue();
                        // 缺失材料归一成空串对占位，统一在 resolve 时按版本不可用/材料不完整失败关闭，
                        // 配置装配阶段不因空值半途中断，报错位置也更贴近真实缺失的版本。
                        if (material == null) {
                            materials.put(materialEntry.getKey(), new KeyMaterial("", ""));
                        } else {
                            materials.put(materialEntry.getKey(), new KeyMaterial(
                                    nullToEmpty(material.getPrivateKey()), nullToEmpty(material.getPublicKey())));
                        }
                    }
                }
                configured.put(keyName, new KeySettings(algorithm, activeKeyId,
                        definition.isRequired(), Map.copyOf(materials)));
            }
        }
        this.settingsByName = Map.copyOf(configured);
        for (Map.Entry<String, KeySettings> entry : settingsByName.entrySet()) {
            if (entry.getValue().required()) {
                // required 密钥必须在启动时完成公私钥解析与匹配校验，任一非法直接拒绝启动。
                resolve(entry.getKey(), entry.getValue().activeKeyId());
            }
        }
    }

    /**
     * 判断指定逻辑密钥名是否在非对称密钥配置中声明。
     *
     * @param keyName 逻辑密钥名
     * @return 已声明该逻辑密钥时返回 true；null 或未声明返回 false
     */
    public boolean hasKey(String keyName) {
        return keyName != null && settingsByName.containsKey(keyName);
    }

    /**
     * 获取指定逻辑密钥的 active 版本密钥对，用于加密。
     *
     * @param keyName 逻辑密钥名
     * @return 解析后的密钥版本
     * @throws CryptoException 逻辑密钥或 active 版本不可用、材料非法时抛出
     */
    public ResolvedKey activeKey(String keyName) {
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
     * 获取指定逻辑密钥 active 版本的公钥视图，用于对外导出公钥。
     *
     * @param keyName 逻辑密钥名
     * @return active 版本公钥与元数据
     * @throws CryptoException 逻辑密钥缺失、active 版本不可用或材料非法时抛出
     */
    public ActivePublicKey activePublicKey(String keyName) {
        if (keyName == null) {
            throw keyUnavailable("logical key is not configured");
        }
        KeySettings settings = settingsByName.get(keyName);
        if (settings == null) {
            throw keyUnavailable("logical key is not configured");
        }
        ResolvedKey resolved = resolve(keyName, settings.activeKeyId());
        KeyMaterial material = settings.materials().get(resolved.keyId());
        // resolve 已保证 active 版本材料存在且公私钥可解析匹配，这里只取配置中的公钥文本，绝不输出私钥。
        return new ActivePublicKey(resolved.keyName(), resolved.keyId(), resolved.algorithm(),
                material.publicKey().trim());
    }

    /**
     * 按信封中的算法与 keyId 解析解密用密钥对；不回退 active 版本。
     *
     * @param keyName   逻辑密钥名
     * @param keyId     信封携带的密钥版本标识
     * @param algorithm 信封携带的算法标识
     * @return 解析后的密钥版本
     * @throws CryptoException 逻辑密钥不存在、算法不匹配或版本不可用时抛出
     */
    public ResolvedKey decryptKey(String keyName, String keyId, String algorithm) {
        if (keyName == null || keyId == null || algorithm == null) {
            throw keyUnavailable("logical key is not configured");
        }
        KeySettings settings = settingsByName.get(keyName);
        if (settings == null) {
            throw keyUnavailable("logical key is not configured");
        }
        // 信封算法与配置不一致按不支持失败关闭：多半是跨逻辑密钥或篡改，
        // 不能改用配置算法尝试解开，否则会掩盖错配并可能解出非预期明文。
        if (!settings.algorithm().equals(algorithm)) {
            throw new CryptoException(CryptoErrors.ALGORITHM_UNSUPPORTED,
                    "envelope algorithm does not match key configuration");
        }
        return resolve(keyName, keyId);
    }

    private ResolvedKey resolve(String keyName, String keyId) {
        KeySettings settings = settingsByName.get(keyName);
        if (settings == null) {
            throw keyUnavailable("logical key is not configured");
        }
        AsymmetricAlgorithmProvider provider = algorithmRegistry.require(settings.algorithm());
        KeyMaterial material = settings.materials().get(keyId);
        // 两者皆空视为该版本根本未配置（KEY_UNAVAILABLE），只缺一半才是材料不完整（KEY_INVALID），
        // 便于运维区分「版本已下线」与「配错了半对密钥」。
        if (material == null || (material.privateKey().isBlank() && material.publicKey().isBlank())) {
            throw keyUnavailable("key version is unavailable");
        }
        if (material.privateKey().isBlank() || material.publicKey().isBlank()) {
            throw new CryptoException(CryptoErrors.KEY_INVALID, "key material is incomplete");
        }
        VersionKey versionKey = new VersionKey(keyName, keyId);
        AsymmetricKeyPair keyPair = resolvedKeyPairs.get(versionKey);
        if (keyPair == null) {
            byte[] privateKeyDer = decodeBase64(material.privateKey());
            byte[] publicKeyDer = decodeBase64(material.publicKey());
            AsymmetricKeyPair parsed = provider.parseKeyPair(privateKeyDer, publicKeyDer);
            if (parsed == null) {
                throw new CryptoException(CryptoErrors.KEY_INVALID, "key material is invalid");
            }
            // 并发解析同一版本时以先入缓存者为准，败者直接用胜者结果，保证同一版本全进程同一密钥对实例。
            AsymmetricKeyPair existing = resolvedKeyPairs.putIfAbsent(versionKey, parsed);
            keyPair = existing == null ? parsed : existing;
        }
        return new ResolvedKey(keyName, keyId, settings.algorithm(), keyPair);
    }

    private byte[] decodeBase64(String materialText) {
        try {
            return Base64.getDecoder().decode(materialText.trim());
        } catch (IllegalArgumentException e) {
            throw new CryptoException(CryptoErrors.KEY_INVALID, "key material is not valid base64");
        }
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static CryptoException keyUnavailable(String detail) {
        return new CryptoException(CryptoErrors.KEY_UNAVAILABLE, detail);
    }

    private static CryptoException configInvalid(String detail) {
        return new CryptoException(CryptoErrors.CONFIG_INVALID, detail);
    }

    /**
     * 单个非对称逻辑密钥的不可变配置。
     *
     * @param algorithm   算法标识
     * @param activeKeyId 当前加密使用的版本标识
     * @param required    是否启动期强制校验
     * @param materials   版本标识到密钥对材料文本的映射
     * @author kewen
     * @since 2026-12-31
     */
    private record KeySettings(String algorithm, String activeKeyId, boolean required,
                               Map<String, KeyMaterial> materials) {
    }

    /**
     * 单个版本的非对称密钥对材料文本。
     *
     * @param privateKey PKCS#8 DER 私钥 Base64 文本
     * @param publicKey  X.509 SPKI DER 公钥 Base64 文本
     * @author kewen
     * @since 2026-12-31
     */
    private record KeyMaterial(String privateKey, String publicKey) {
    }

    /**
     * 逻辑密钥名与版本标识组成的缓存键。
     *
     * @param keyName 逻辑密钥名
     * @param keyId   版本标识
     * @author kewen
     * @since 2026-12-31
     */
    private record VersionKey(String keyName, String keyId) {
    }

    /**
     * 解析后的密钥版本，仅在 crypto-impl 内部传递。
     *
     * @param keyName   逻辑密钥名
     * @param keyId     版本标识
     * @param algorithm 算法标识
     * @param keyPair   算法提供者解析后的密钥对
     * @author kewen
     * @since 2026-12-31
     */
    public record ResolvedKey(String keyName, String keyId, String algorithm, AsymmetricKeyPair keyPair) {
    }
}
