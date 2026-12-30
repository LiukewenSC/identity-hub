package com.cu.identityhub.host.dictionary.internal;

import com.cu.identityhub.host.dictionary.DictionaryErrors;
import com.cu.identityhub.host.dictionary.DictionaryException;
import com.cu.identityhub.host.dictionary.DictionaryOption;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.List;

/**
 * 数据字典 LIST 选项 JSON 编解码器：保持选项顺序，读取时校验结构但不重复业务唯一性校验。
 *
 * @author kewen
 * @since 2026-12-30
 */
public final class DictionaryOptionCodec {

    /** JSON 处理器。 */
    private final ObjectMapper objectMapper;

    /**
     * 创建选项编解码器。
     *
     * @param objectMapper JSON 处理器
     */
    public DictionaryOptionCodec(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * 序列化选项列表；空列表返回 null。
     *
     * @param options 选项列表
     * @return JSON 文本或 null
     */
    public String serialize(List<DictionaryOption> options) {
        if (options == null || options.isEmpty()) {
            return null;
        }
        ArrayNode array = objectMapper.createArrayNode();
        for (DictionaryOption option : options) {
            ObjectNode item = objectMapper.createObjectNode();
            item.put("value", option.value());
            item.put("label", option.label());
            array.add(item);
        }
        return objectMapper.writeValueAsString(array);
    }

    /**
     * 反序列化选项列表；空白输入返回空列表，结构损坏时抛出字典字段错误。
     *
     * @param json 选项 JSON
     * @return 有序不可变选项列表
     * @throws DictionaryException JSON 或选项结构非法时抛出
     */
    public List<DictionaryOption> deserialize(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            JsonNode root = objectMapper.readTree(json);
            if (root == null || !root.isArray()) {
                throw invalid();
            }
            List<DictionaryOption> result = new ArrayList<>();
            for (JsonNode item : root) {
                if (item == null || !item.isObject()) {
                    throw invalid();
                }
                JsonNode valueNode = item.get("value");
                JsonNode labelNode = item.get("label");
                if (valueNode == null || !valueNode.isTextual()
                        || labelNode == null || !labelNode.isTextual()) {
                    throw invalid();
                }
                String value = valueNode.asText();
                String label = labelNode.asText();
                if (value.isBlank() || label.isBlank()) {
                    throw invalid();
                }
                result.add(new DictionaryOption(value, label));
            }
            return List.copyOf(result);
        } catch (DictionaryException e) {
            throw e;
        } catch (RuntimeException e) {
            throw invalid();
        }
    }

    private DictionaryException invalid() {
        return new DictionaryException(DictionaryErrors.INVALID_FIELD, "options", "options: INVALID_JSON");
    }
}
