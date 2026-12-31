package com.cu.identityhub.host.crypto.internal.signature;

import com.cu.identityhub.host.crypto.CryptoErrors;
import com.cu.identityhub.host.crypto.CryptoException;
import com.cu.identityhub.host.crypto.internal.common.CryptoTokenFormat;
import com.cu.identityhub.host.crypto.internal.signature.algorithm.SignatureAlgorithmProvider;
import com.cu.identityhub.host.crypto.internal.signature.algorithm.SignatureAlgorithmRegistry;
import com.cu.identityhub.host.crypto.internal.signature.algorithm.SignatureKeyMaterial;

import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * 签名配置化密钥环：按逻辑密钥名与版本解析签名密钥材料，支持纯验签公钥、多版本共存与失败关闭。
 *
 * <p>{@code required=true} 的逻辑密钥在构造时校验全部已声明版本材料与 active 私钥，校验失败阻断启动；
 * 非 required 密钥允许缺失，首次使用时才解析并失败关闭。签名只取 active 版本并要求私钥；验签严格按
 * 信封 keyId 查找保留版本公钥，绝不回退 active 或其它密钥。解析结果只缓存在本对象内部，不暴露给
 * 调用方或日志。</p>
 *
 * @author kewen
 * @since 2026-12-31
 */
public final class SignatureKeyRing {

    /** 逻辑密钥名到已校验配置的不可变映射。 */
    private final Map<String, KeySettings> settingsByName;

    /** 签名算法注册表，用于校验算法可用性与调用密钥材料解析。 */
    private final SignatureAlgorithmRegistry algorithmRegistry;

    /** 已解析签名密钥材料缓存。 */
    private final ConcurrentMap<VersionKey, SignatureKeyMaterial> resolvedMaterials = new ConcurrentHashMap<>();

    /**
     * 校验配置结构并对 required 密钥执行启动期校验。
     *
     * @param properties        签名密钥环配置属性
     * @param algorithmRegistry 签名算法注册表
     * @throws CryptoException 配置非法或 required 密钥不可用时抛出
     */
    public SignatureKeyRing(SignatureKeyProperties properties, SignatureAlgorithmRegistry algorithmRegistry) {
        if (properties == null || algorithmRegistry == null) {
            throw configInvalid("signature crypto properties are missing");
        }
        this.algorithmRegistry = algorithmRegistry;
        Map<String, KeySettings> configured = new LinkedHashMap<>();
        Map<String, SignatureKeyProperties.KeyDefinition> source = properties.getKeys();
        if (source != null) {
            for (Map.Entry<String, SignatureKeyProperties.KeyDefinition> entry : source.entrySet()) {
                String keyName = entry.getKey();
                SignatureKeyProperties.KeyDefinition definition = entry.getValue();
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
                if (activeKeyId != null && !CryptoTokenFormat.isValidToken(activeKeyId)) {
                    throw configInvalid("active key id is invalid");
                }
                Map<String, KeyMaterial> materials = new LinkedHashMap<>();
                Map<String, SignatureKeyProperties.KeyMaterial> sourceMaterials = definition.getMaterials();
                if (sourceMaterials != null) {
                    for (Map.Entry<String, SignatureKeyProperties.KeyMaterial> materialEntry
                            : sourceMaterials.entrySet()) {
                        if (!CryptoTokenFormat.isValidToken(materialEntry.getKey())) {
                            throw configInvalid("key version id is invalid");
                        }
                        SignatureKeyProperties.KeyMaterial material = materialEntry.getValue();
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
                validateRequired(entry.getKey(), entry.getValue());
            }
        }
    }

    /**
     * 判断指定逻辑密钥名是否在签名密钥配置中声明。
     *
     * @param keyName 逻辑密钥名
     * @return 已声明该逻辑密钥时返回 true；null 或未声明返回 false
     */
    public boolean hasKey(String keyName) {
        return keyName != null && settingsByName.containsKey(keyName);
    }

    /**
     * 获取指定逻辑密钥的 active 版本签名密钥材料；要求 active 版本已配置且具备私钥。
     *
     * @param keyName 逻辑密钥名
     * @return 解析后的签名密钥版本
     * @throws CryptoException 逻辑密钥或 active 版本不可用、缺少私钥、材料非法时抛出
     */
    public ResolvedKey signingKey(String keyName) {
        if (keyName == null) {
            throw keyUnavailable("logical key is not configured");
        }
        KeySettings settings = settingsByName.get(keyName);
        if (settings == null) {
            throw keyUnavailable("logical key is not configured");
        }
        if (settings.activeKeyId() == null) {
            throw keyUnavailable("active signing key is not configured");
        }
        ResolvedKey resolved = resolve(keyName, settings.activeKeyId());
        if (!resolved.material().hasPrivateKey()) {
            throw keyUnavailable("signing private key is unavailable");
        }
        return resolved;
    }

    /**
     * 按信封中的算法与 keyId 解析验签用公钥材料；不回退 active 版本或其它密钥。
     *
     * @param keyName   逻辑密钥名
     * @param keyId     信封携带的密钥版本标识
     * @param algorithm 信封携带的算法标识
     * @return 解析后的签名密钥版本
     * @throws CryptoException 逻辑密钥不存在、算法不匹配或版本不可用时抛出
     */
    public ResolvedKey verifyKey(String keyName, String keyId, String algorithm) {
        if (keyName == null || keyId == null || algorithm == null) {
            throw keyUnavailable("logical key is not configured");
        }
        KeySettings settings = settingsByName.get(keyName);
        if (settings == null) {
            throw keyUnavailable("logical key is not configured");
        }
        if (!settings.algorithm().equals(algorithm)) {
            throw new CryptoException(CryptoErrors.ALGORITHM_UNSUPPORTED,
                    "envelope algorithm does not match key configuration");
        }
        return resolve(keyName, keyId);
    }

    private void validateRequired(String keyName, KeySettings settings) {
        if (settings.materials().isEmpty()) {
            throw keyUnavailable("key material is missing");
        }
        // required=true 时必须校验全部保留版本，避免旧版本材料损坏直到验证历史签名才暴露。
        for (String keyId : settings.materials().keySet()) {
            resolve(keyName, keyId);
        }
        if (settings.activeKeyId() != null) {
            signingKey(keyName);
        }
    }

    private ResolvedKey resolve(String keyName, String keyId) {
        KeySettings settings = settingsByName.get(keyName);
        if (settings == null) {
            throw keyUnavailable("logical key is not configured");
        }
        SignatureAlgorithmProvider provider = algorithmRegistry.require(settings.algorithm());
        KeyMaterial material = settings.materials().get(keyId);
        if (material == null) {
            throw keyUnavailable("key version is unavailable");
        }
        if (material.publicKey().isBlank()) {
            throw new CryptoException(CryptoErrors.KEY_INVALID, "public key is missing");
        }
        VersionKey versionKey = new VersionKey(keyName, keyId);
        SignatureKeyMaterial keyMaterial = resolvedMaterials.get(versionKey);
        if (keyMaterial == null) {
            byte[] privateKeyDer = material.privateKey().isBlank()
                    ? null : decodeBase64(material.privateKey());
            byte[] publicKeyDer = decodeBase64(material.publicKey());
            SignatureKeyMaterial parsed = provider.parseKeyMaterial(privateKeyDer, publicKeyDer);
            if (parsed == null || parsed.hasPrivateKey() != (privateKeyDer != null)) {
                throw new CryptoException(CryptoErrors.KEY_INVALID, "key material is invalid");
            }
            SignatureKeyMaterial existing = resolvedMaterials.putIfAbsent(versionKey, parsed);
            keyMaterial = existing == null ? parsed : existing;
        }
        return new ResolvedKey(keyName, keyId, settings.algorithm(), keyMaterial);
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
     * 单个签名逻辑密钥的不可变配置。
     *
     * @param algorithm   算法标识
     * @param activeKeyId 当前签名使用的版本标识；纯验签时为 null
     * @param required    是否启动期强制校验
     * @param materials   版本标识到密钥材料文本的映射
     * @author kewen
     * @since 2026-12-31
     */
    private record KeySettings(String algorithm, String activeKeyId, boolean required,
                               Map<String, KeyMaterial> materials) {
    }

    /**
     * 单个版本的签名密钥材料文本。
     *
     * @param privateKey PKCS#8 DER 私钥 Base64 文本；可为空串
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
     * 解析后的签名密钥版本，仅在 crypto-impl 内部传递。
     *
     * @param keyName  逻辑密钥名
     * @param keyId    版本标识
     * @param algorithm 算法标识
     * @param material 算法提供者解析后的密钥材料
     * @author kewen
     * @since 2026-12-31
     */
    public record ResolvedKey(String keyName, String keyId, String algorithm,
                              SignatureKeyMaterial material) {
    }
}
