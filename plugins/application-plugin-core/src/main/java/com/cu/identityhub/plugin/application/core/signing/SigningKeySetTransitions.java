package com.cu.identityhub.plugin.application.core.signing;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * 密钥集状态机：只负责状态迁移、不变量和容量控制，不生成或解析密钥材料。
 *
 * @author kewen
 * @since 2026-12-10
 */
public final class SigningKeySetTransitions {

    private SigningKeySetTransitions() {
    }

    /**
     * 生成 NEXT 密钥：已有 NEXT 时拒绝，避免覆盖已预发布的公钥。
     *
     * @param current 当前密钥集
     * @param nextKey 新的 NEXT 密钥
     * @return 更新后的密钥集
     * @throws SigningKeyException 已有 NEXT、标识重复或容量不足时抛出
     */
    public static SigningKeySet rotate(SigningKeySet current, SigningKeyEntry nextKey) {
        Objects.requireNonNull(current, "current");
        Objects.requireNonNull(nextKey, "nextKey");
        // 1. 轮转候选必须是 NEXT：轮转只负责“预发布”，不能直接拿 ACTIVE/RETIRED 重新进入签名链。
        if (nextKey.status() != SigningKeyStatus.NEXT) {
            throw new SigningKeyException(SigningKeyError.OPERATION_NOT_ALLOWED,
                    "rotated key must be in NEXT state");
        }
        // 2. 私钥材料必须存在：公钥可以发布，但后续激活后还要用私钥签名。
        if (!nextKey.hasPrivateMaterial()) {
            throw new SigningKeyException(SigningKeyError.INVALID_STATE,
                    "NEXT signing key must contain private material");
        }
        // 3. 已有 NEXT 时拒绝再次轮转：同一时间只允许一把预发布密钥，避免验证方不知道该信任哪把。
        if (current.nextKey().isPresent()) {
            throw new SigningKeyException(SigningKeyError.OPERATION_NOT_ALLOWED,
                    "a NEXT signing key already exists");
        }
        // 4. keyId 是客户端选择公钥的依据，重复会直接破坏验签。
        if (current.findKey(nextKey.keyId()).isPresent()) {
            throw new SigningKeyException(SigningKeyError.STATE_CONFLICT,
                    "signing key id already exists");
        }
        // 5. 先腾出容量：容量满时只能清理 DESTROYED tombstone，不能删除仍在发布的密钥。
        List<SigningKeyEntry> keys = new ArrayList<>(ensureCapacity(current.keys()));
        keys.add(nextKey);
        return new SigningKeySet(current.version(), keys);
    }

    /**
     * 激活 NEXT 密钥：新密钥变为 ACTIVE，原 ACTIVE 变为 RETIRED。
     *
     * @param current 当前密钥集
     * @param keyId 待激活密钥标识
     * @param now 当前时间
     * @return 激活结果
     * @throws SigningKeyException 密钥不存在或状态不允许时抛出
     */
    public static ActivateResult activate(SigningKeySet current, String keyId, Instant now) {
        Objects.requireNonNull(current, "current");
        Objects.requireNonNull(now, "now");
        // 1. 先定位 NEXT 密钥，密钥不存在时直接返回 NOT_FOUND。
        SigningKeyEntry next = requireKey(current, keyId);
        // 2. 只有 NEXT 能激活；ACTIVE/RETIRED/DISABLED 都不能走这个入口。
        if (next.status() != SigningKeyStatus.NEXT) {
            throw new SigningKeyException(SigningKeyError.OPERATION_NOT_ALLOWED,
                    "only a NEXT signing key can be activated");
        }
        // 3. 读取当前 ACTIVE：激活后它必须降为 RETIRED，保证任何时刻只有一把签名私钥。
        SigningKeyEntry active = current.requireActiveKey();
        String at = now.toString();
        // 4. 新密钥写 activatedAt；旧密钥写 retiredAt，公钥继续发布供旧令牌/断言验签。
        SigningKeyEntry activated = transition(next, SigningKeyStatus.ACTIVE,
                at, null, null, null, next.material());
        SigningKeyEntry retired = transition(active, SigningKeyStatus.RETIRED,
                active.activatedAt(), at, null, null, active.material());
        // 5. 按 keyId 替换原条目，其他密钥保持不变。
        List<SigningKeyEntry> keys = new ArrayList<>(current.keys().size());
        for (SigningKeyEntry key : current.keys()) {
            if (key.keyId().equals(activated.keyId())) {
                keys.add(activated);
            } else if (key.keyId().equals(retired.keyId())) {
                keys.add(retired);
            } else {
                keys.add(key);
            }
        }
        return new ActivateResult(new SigningKeySet(current.version(), keys), activated, retired);
    }

    /**
     * 停用 NEXT 或 RETIRED 密钥；ACTIVE 必须通过激活另一把或紧急轮转替换。
     *
     * @param current 当前密钥集
     * @param keyId 待停用密钥标识
     * @param now 当前时间
     * @param reason 停用原因；为空时记为 MANUAL
     * @return 更新后的密钥集
     * @throws SigningKeyException 密钥不存在或状态不允许时抛出
     */
    public static SigningKeySet disable(SigningKeySet current, String keyId, Instant now, String reason) {
        Objects.requireNonNull(current, "current");
        Objects.requireNonNull(now, "now");
        // 1. 先定位密钥，密钥不存在时返回 NOT_FOUND。
        SigningKeyEntry key = requireKey(current, keyId);
        // 2. ACTIVE 不能直接停用：否则会立刻中断签名；必须先激活另一把，或使用紧急轮转。
        if (key.status() == SigningKeyStatus.ACTIVE) {
            throw new SigningKeyException(SigningKeyError.OPERATION_NOT_ALLOWED,
                    "ACTIVE signing key cannot be disabled directly");
        }
        // 3. 只允许 NEXT/RETIRED 停用；DISABLED/DESTROYED 不支持重复停用。
        if (key.status() != SigningKeyStatus.NEXT && key.status() != SigningKeyStatus.RETIRED) {
            throw new SigningKeyException(SigningKeyError.OPERATION_NOT_ALLOWED,
                    "only NEXT or RETIRED signing key can be disabled");
        }
        // 4. 停用只改状态和 disabledAt，不删除材料；材料删除由 destroy 负责。
        SigningKeyEntry disabled = transition(key, SigningKeyStatus.DISABLED,
                key.activatedAt(), key.retiredAt(), now.toString(),
                reason == null || reason.isBlank() ? "MANUAL" : reason, key.material());
        return new SigningKeySet(current.version(), replace(current.keys(), disabled));
    }

    /**
     * 销毁 DISABLED 密钥并删除私钥材料，保留公钥用于历史展示。
     *
     * @param current 当前密钥集
     * @param keyId 待销毁密钥标识
     * @param now 当前时间
     * @return 更新后的密钥集
     * @throws SigningKeyException 密钥不存在或状态不允许时抛出
     */
    public static SigningKeySet destroy(SigningKeySet current, String keyId, Instant now) {
        Objects.requireNonNull(current, "current");
        Objects.requireNonNull(now, "now");
        // 1. 先定位密钥，密钥不存在时返回 NOT_FOUND。
        SigningKeyEntry key = requireKey(current, keyId);
        // 2. 只有 DISABLED 才允许销毁：先停止发布和签名，再删除私钥，避免误删仍在使用的密钥。
        if (key.status() != SigningKeyStatus.DISABLED) {
            throw new SigningKeyException(SigningKeyError.OPERATION_NOT_ALLOWED,
                    "only a DISABLED signing key can be destroyed");
        }
        // 3. 保留 publicMaterial 供管理面历史展示；只清除 privateMaterial，销毁后不可恢复。
        SigningKeyEntry destroyed = transition(key, SigningKeyStatus.DESTROYED,
                key.activatedAt(), key.retiredAt(), key.disabledAt(), key.reason(),
                key.material().withoutPrivateMaterial());
        return new SigningKeySet(current.version(), replace(current.keys(), destroyed));
    }

    /**
     * 紧急轮转：使用已有 NEXT 或新的 NEXT 候选密钥，立即激活并停用旧 ACTIVE。
     *
     * @param current 当前密钥集
     * @param candidate 已有 NEXT 或新生成的 NEXT 候选密钥
     * @param now 当前时间
     * @param reason 紧急原因；为空时记为 COMPROMISED
     * @return 紧急轮转结果
     * @throws SigningKeyException 候选密钥非法、标识冲突或状态不允许时抛出
     */
    public static EmergencyRotateResult emergencyRotate(SigningKeySet current,
                                                        SigningKeyEntry candidate,
                                                        Instant now,
                                                        String reason) {
        Objects.requireNonNull(current, "current");
        Objects.requireNonNull(candidate, "candidate");
        Objects.requireNonNull(now, "now");
        // 1. 候选必须是 NEXT：紧急轮转只替换 ACTIVE，不能把旧状态直接塞进签名链。
        if (candidate.status() != SigningKeyStatus.NEXT) {
            throw new SigningKeyException(SigningKeyError.OPERATION_NOT_ALLOWED,
                    "emergency rotation candidate must be in NEXT state");
        }
        // 紧急候选同样必须带私钥：只有公钥的候选激活后无法签名，等于把系统换到一把哑钥上。
        if (!candidate.hasPrivateMaterial()) {
            throw new SigningKeyException(SigningKeyError.INVALID_STATE,
                    "emergency rotation candidate must contain private material");
        }
        // 2. 旧 ACTIVE 必须存在，否则 key set 已经损坏，不能继续做紧急切换。
        SigningKeyEntry active = current.requireActiveKey();
        Optional<SigningKeyEntry> existingNext = current.nextKey();
        // 3. 已有 NEXT 时只能复用它，避免紧急操作绕过已预发布的密钥、造成新的信任集分叉。
        if (existingNext.isPresent() && !existingNext.get().keyId().equals(candidate.keyId())) {
            throw new SigningKeyException(SigningKeyError.STATE_CONFLICT,
                    "existing NEXT signing key must be used for emergency rotation");
        }
        if (existingNext.isEmpty() && current.findKey(candidate.keyId()).isPresent()) {
            throw new SigningKeyException(SigningKeyError.STATE_CONFLICT,
                    "signing key id already exists");
        }

        String at = now.toString();
        // 4. 新密钥立即 ACTIVE；旧密钥立即 DISABLED 并记录原因。
        SigningKeyEntry activated = transition(candidate, SigningKeyStatus.ACTIVE,
                at, null, null, null, candidate.material());
        // 5. 旧密钥不再发布，但私钥材料保留用于事后取证，管理员可后续销毁。
        SigningKeyEntry disabled = transition(active, SigningKeyStatus.DISABLED,
                active.activatedAt(), active.retiredAt(), at,
                reason == null || reason.isBlank() ? "COMPROMISED" : reason, active.material());

        // 6. 重建密钥列表：复用 NEXT 时替换两条；没有 NEXT 时先清理容量再追加新密钥。
        List<SigningKeyEntry> source = existingNext.isEmpty()
                ? ensureCapacity(current.keys()) : current.keys();
        List<SigningKeyEntry> keys = new ArrayList<>(source.size() + (existingNext.isEmpty() ? 1 : 0));
        for (SigningKeyEntry key : source) {
            if (key.keyId().equals(activated.keyId())) {
                keys.add(activated);
            } else if (key.keyId().equals(disabled.keyId())) {
                keys.add(disabled);
            } else {
                keys.add(key);
            }
        }
        if (existingNext.isEmpty()) {
            keys.add(activated);
        }
        return new EmergencyRotateResult(new SigningKeySet(current.version(), keys), activated, disabled);
    }

    private static SigningKeyEntry requireKey(SigningKeySet keySet, String keyId) {
        if (keyId == null || keyId.isBlank()) {
            throw new SigningKeyException(SigningKeyError.OPERATION_NOT_ALLOWED, "keyId: REQUIRED");
        }
        return keySet.findKey(keyId)
                .orElseThrow(() -> new SigningKeyException(SigningKeyError.NOT_FOUND,
                        "signing key not found: " + keyId));
    }

    private static SigningKeyEntry transition(SigningKeyEntry key,
                                              SigningKeyStatus status,
                                              String activatedAt,
                                              String retiredAt,
                                              String disabledAt,
                                              String reason,
                                              SigningKeyMaterial material) {
        return new SigningKeyEntry(key.keyId(), status, key.createdAt(), activatedAt,
                retiredAt, disabledAt, reason, key.notAfter(), material);
    }

    private static List<SigningKeyEntry> replace(List<SigningKeyEntry> keys, SigningKeyEntry replacement) {
        return keys.stream()
                .map(key -> key.keyId().equals(replacement.keyId()) ? replacement : key)
                .toList();
    }

    /**
     * 确保还能新增一把密钥；容量已满时优先清理最旧的 DESTROYED 条目。
     */
    private static List<SigningKeyEntry> ensureCapacity(List<SigningKeyEntry> keys) {
        List<SigningKeyEntry> pruned = new ArrayList<>(keys);
        if (pruned.size() < SigningKeySet.MAX_KEYS) {
            return pruned;
        }
        // key set 存在 TEXT 字段中，必须限制条目数；优先清理最旧的 DESTROYED tombstone，
        // 保留仍可验签的 ACTIVE/NEXT/RETIRED。
        List<SigningKeyEntry> destroyed = pruned.stream()
                .filter(key -> key.status() == SigningKeyStatus.DESTROYED)
                .sorted(Comparator.comparing(SigningKeyEntry::createdAt,
                        Comparator.nullsFirst(Comparator.naturalOrder())))
                .toList();
        for (SigningKeyEntry key : destroyed) {
            if (pruned.size() < SigningKeySet.MAX_KEYS) {
                break;
            }
            pruned.removeIf(candidate -> candidate.keyId().equals(key.keyId()));
        }
        if (pruned.size() >= SigningKeySet.MAX_KEYS) {
            throw new SigningKeyException(SigningKeyError.OPERATION_NOT_ALLOWED,
                    "signing key set limit reached; destroy old keys first");
        }
        return pruned;
    }

    /**
     * 激活结果。
     *
     * @param keySet 更新后的密钥集
     * @param activated 新 ACTIVE 密钥
     * @param retired 原 ACTIVE 退休后的密钥
     * @author kewen
     * @since 2026-12-10
     */
    public record ActivateResult(SigningKeySet keySet,
                                 SigningKeyEntry activated,
                                 SigningKeyEntry retired) {
    }

    /**
     * 紧急轮转结果。
     *
     * @param keySet 更新后的密钥集
     * @param activated 新 ACTIVE 密钥
     * @param disabled 旧 ACTIVE 停用后的密钥
     * @author kewen
     * @since 2026-12-10
     */
    public record EmergencyRotateResult(SigningKeySet keySet,
                                        SigningKeyEntry activated,
                                        SigningKeyEntry disabled) {
    }
}
