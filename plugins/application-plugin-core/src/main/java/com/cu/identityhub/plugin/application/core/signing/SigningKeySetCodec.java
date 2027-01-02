package com.cu.identityhub.plugin.application.core.signing;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 签名密钥集 JSON 编解码与结构校验：只校验通用信封，不解释插件私有的材料内容。
 *
 * @author kewen
 * @since 2026-12-10
 */
public final class SigningKeySetCodec {

    /** 密钥集编解码诊断日志；只记录异常类型，不记录密钥材料。 */
    private static final Logger log = LoggerFactory.getLogger(SigningKeySetCodec.class);

    /** JSON 处理器。 */
    private final ObjectMapper objectMapper;

    /**
     * 构造编解码器。
     *
     * @param objectMapper JSON 处理器
     */
    public SigningKeySetCodec(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * 判断状态值是否使用 key set 信封；无法解析时按损坏 key set 处理，避免误判为旧格式。
     *
     * @param json 状态值
     * @return 使用 key set 信封或无法解析时返回 true
     */
    public boolean isEnvelope(String json) {
        try {
            JsonNode root = objectMapper.readTree(json);
            return root != null && root.isObject() && (root.has("version") || root.has("keys"));
        } catch (Exception e) {
            log.debug("Signing key set envelope check failed: exception={}",
                    e.getClass().getSimpleName());
            return true;
        }
    }

    /**
     * 解析并校验 key set。
     *
     * @param json 状态值
     * @return 密钥集
     * @throws SigningKeyException 版本不支持、结构非法或状态约束不满足时抛出
     */
    public SigningKeySet parse(String json) {
        try {
            // 1. 先做结构校验：必须是对象、version 是整数、keys 是数组。
            JsonNode root = objectMapper.readTree(json);
            if (root == null || !root.isObject()) {
                throw invalid("signing key set must be a JSON object");
            }
            JsonNode versionNode = root.get("version");
            if (versionNode == null || !versionNode.isInt()) {
                throw invalid("signing key set version is required");
            }
            if (versionNode.asInt() != SigningKeySet.CURRENT_VERSION) {
                throw invalid("unsupported signing key set version");
            }
            JsonNode keysNode = root.get("keys");
            if (keysNode == null || !keysNode.isArray()) {
                throw invalid("signing key set keys must be an array");
            }
            // 2. 反序列化为 key set，再校验唯一 ACTIVE、NEXT 数量和材料约束。
            SigningKeySet keySet = objectMapper.readValue(json, SigningKeySet.class);
            validate(keySet);
            return keySet;
        } catch (SigningKeyException e) {
            throw e;
        } catch (Exception e) {
            // 3. 任何解析失败统一归一化，不把 JSON 或密钥材料带进异常或日志。
            log.warn("Signing key set parse failed: exception={}", e.getClass().getSimpleName());
            throw invalid("invalid signing key set");
        }
    }

    /**
     * 序列化 key set。
     *
     * @param keySet 密钥集
     * @return JSON 字符串
     * @throws SigningKeyException 序列化失败时抛出
     */
    public String serialize(SigningKeySet keySet) {
        try {
            return objectMapper.writeValueAsString(keySet);
        } catch (Exception e) {
            log.error("Signing key set serialization failed: exception={}",
                    e.getClass().getSimpleName());
            throw new SigningKeyException(SigningKeyError.INVALID_STATE,
                    "unable to serialize signing key set");
        }
    }

    private void validate(SigningKeySet keySet) {
        if (keySet.version() != SigningKeySet.CURRENT_VERSION) {
            throw invalid("unsupported signing key set version");
        }
        // 条目上限防 plugin_state 膨胀：key set 整存一个 TEXT，历史 retired 无上限囤积会拖慢每次读写与发布。
        if (keySet.keys().size() > SigningKeySet.MAX_KEYS) {
            throw invalid("signing key set exceeds maximum key count");
        }
        long keyIdCount = keySet.keys().stream().map(SigningKeyEntry::keyId).distinct().count();
        if (keyIdCount != keySet.keys().size()) {
            // keyId 是客户端选择公钥的依据，重复会导致验签随机失败。
            throw invalid("signing key set contains duplicate key ids");
        }
        if (keySet.activeKeys().size() != 1) {
            throw invalid("signing key set must contain exactly one ACTIVE key");
        }
        if (keySet.keys().stream().filter(key -> key.status() == SigningKeyStatus.NEXT).count() > 1) {
            throw invalid("signing key set must contain at most one NEXT key");
        }
        for (SigningKeyEntry key : keySet.keys()) {
            // DESTROYED 还留私钥等于销毁没发生：泄露面与可恢复性都与 DISABLED 无异，必须视为损坏拒绝加载。
            if (key.status() == SigningKeyStatus.DESTROYED && key.hasPrivateMaterial()) {
                throw invalid("destroyed signing key must not contain private material");
            }
            if (key.status() != SigningKeyStatus.DESTROYED && !key.hasPrivateMaterial()) {
                // 非 DESTROYED 却没有私钥，说明状态或材料被写坏，不能继续签名。
                throw invalid("signing key must contain private material");
            }
        }
    }

    private SigningKeyException invalid(String message) {
        return new SigningKeyException(SigningKeyError.INVALID_STATE, message);
    }
}
