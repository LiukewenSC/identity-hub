package com.cu.identityhub.plugin.application.core.signing;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * 单个插件的全局签名密钥集：同一时间只有一把 ACTIVE，NEXT/ACTIVE/RETIRED 公钥可同时发布。
 *
 * @param version 密钥集版本
 * @param keys 密钥条目
 * @author kewen
 * @since 2026-12-10
 */
public record SigningKeySet(int version, List<SigningKeyEntry> keys) {

    /** 当前密钥集版本。 */
    public static final int CURRENT_VERSION = 1;

    /** 单个插件密钥集最多保留的密钥条目数。 */
    public static final int MAX_KEYS = 10;

    public SigningKeySet {
        // 拷贝成不可变列表：外部持有原列表引用时不能绕过状态机直接增删条目、破坏唯一 ACTIVE 不变量。
        keys = keys == null ? List.of() : List.copyOf(keys);
    }

    /**
     * 返回空密钥集。
     *
     * @return 当前版本的空密钥集
     */
    public static SigningKeySet empty() {
        return new SigningKeySet(CURRENT_VERSION, List.of());
    }

    /**
     * 返回所有 ACTIVE 密钥；正常情况下最多一把。
     *
     * @return ACTIVE 密钥列表
     */
    public List<SigningKeyEntry> activeKeys() {
        return keys.stream().filter(key -> key.status() == SigningKeyStatus.ACTIVE).toList();
    }

    /**
     * 返回唯一 ACTIVE 密钥；不存在或多于一把时返回空。
     *
     * @return ACTIVE 密钥
     */
    public Optional<SigningKeyEntry> activeKey() {
        List<SigningKeyEntry> active = activeKeys();
        return active.size() == 1 ? Optional.of(active.get(0)) : Optional.empty();
    }

    /**
     * 返回唯一 ACTIVE 密钥，不存在或多于一把时抛出归一化异常。
     *
     * @return ACTIVE 密钥
     * @throws SigningKeyException 密钥集不满足唯一 ACTIVE 约束时抛出
     */
    public SigningKeyEntry requireActiveKey() {
        List<SigningKeyEntry> active = activeKeys();
        // 唯一 ACTIVE 是签名与发布的前置条件；多于一把说明状态被并发或迁移写坏，必须 fail-closed。
        if (active.size() != 1) {
            throw new SigningKeyException(SigningKeyError.INVALID_STATE,
                    "signing key set must contain exactly one ACTIVE key");
        }
        return active.get(0);
    }

    /**
     * 返回唯一 NEXT 密钥；不存在或多于一把时返回空。
     *
     * @return NEXT 密钥
     */
    public Optional<SigningKeyEntry> nextKey() {
        List<SigningKeyEntry> next = keys.stream()
                .filter(key -> key.status() == SigningKeyStatus.NEXT)
                .toList();
        return next.size() == 1 ? Optional.of(next.get(0)) : Optional.empty();
    }

    /**
     * 按标识查找密钥。
     *
     * @param keyId 密钥标识
     * @return 匹配的密钥
     */
    public Optional<SigningKeyEntry> findKey(String keyId) {
        return keys.stream().filter(key -> key.keyId().equals(keyId)).findFirst();
    }

    /**
     * 返回应发布公钥的密钥：ACTIVE 优先，其次 NEXT，最后 RETIRED；RETIRED 按创建时间倒序。
     *
     * @return 可发布密钥列表
     */
    public List<SigningKeyEntry> publishedKeys() {
        // 发布顺序固定为 ACTIVE → NEXT → RETIRED；SAML SP 只取第一张证书时仍能拿到当前签名证书。
        return keys.stream()
                .filter(key -> key.status().published())
                .sorted(Comparator
                        .comparingInt((SigningKeyEntry key) -> publishOrder(key.status()))
                        .thenComparing(SigningKeyEntry::createdAt,
                                Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    private int publishOrder(SigningKeyStatus status) {
        return switch (status) {
            case ACTIVE -> 0;
            case NEXT -> 1;
            case RETIRED -> 2;
            default -> 3;
        };
    }
}
