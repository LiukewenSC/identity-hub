package com.cu.identityhub.host.dictionary.internal;

import com.cu.identityhub.host.dictionary.DictionaryErrors;
import com.cu.identityhub.host.dictionary.DictionaryException;
import com.cu.identityhub.host.dictionary.DictionaryMaskConfig;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * 展示脱敏规则 JSON 编解码器：只负责结构读写，规则类型与参数的业务校验由脱敏策略处理。
 *
 * @author kewen
 * @since 2026-12-31
 */
public final class DictionaryMaskConfigCodec {

    /** JSON 处理器。 */
    private final ObjectMapper objectMapper;

    /**
     * 创建规则配置编解码器。
     *
     * @param objectMapper JSON 处理器
     */
    public DictionaryMaskConfigCodec(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * 序列化展示脱敏规则配置；空配置返回 null。
     *
     * @param config 规则配置
     * @return JSON 文本或 null
     */
    public String serialize(DictionaryMaskConfig config) {
        if (config == null) {
            return null;
        }
        ObjectNode node = objectMapper.createObjectNode();
        node.put("type", config.type());
        if (config.prefix() != null) {
            node.put("prefix", config.prefix());
        }
        if (config.suffix() != null) {
            node.put("suffix", config.suffix());
        }
        return objectMapper.writeValueAsString(node);
    }

    /**
     * 反序列化展示脱敏规则配置；空白输入返回 null，JSON 结构损坏时抛出脱敏失败错误。
     *
     * @param json 规则配置 JSON
     * @return 规则配置或 null
     * @throws DictionaryException JSON 或规则配置结构非法时抛出
     */
    public DictionaryMaskConfig deserialize(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            JsonNode root = objectMapper.readTree(json);
            if (root == null || !root.isObject()) {
                throw invalid();
            }
            JsonNode typeNode = root.get("type");
            if (typeNode == null || !typeNode.isTextual() || typeNode.asText().isBlank()) {
                throw invalid();
            }
            Integer prefix = readOptionInteger(root.get("prefix"));
            Integer suffix = readOptionInteger(root.get("suffix"));
            return new DictionaryMaskConfig(typeNode.asText(), prefix, suffix);
        } catch (DictionaryException e) {
            throw e;
        } catch (RuntimeException e) {
            throw invalid();
        }
    }

    private static Integer readOptionInteger(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (!node.isInt()) {
            throw invalid();
        }
        return node.asInt();
    }

    private static DictionaryException invalid() {
        return new DictionaryException(DictionaryErrors.MASK_FAILED, "maskConfig", "maskConfig: INVALID_JSON");
    }
}
