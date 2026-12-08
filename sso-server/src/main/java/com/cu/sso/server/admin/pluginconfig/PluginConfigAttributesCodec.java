package com.cu.sso.server.admin.pluginconfig;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * 插件私有配置的通用编解码与校验：认证源和应用实例管理共用。
 *
 * <p>本类只认识 schema 声明的通用类型与约束，不解释 issuer、clientSecret、
 * redirectUris 等协议语义。字段错误只携带字段键与错误类型。</p>
 * @author kewen
 * @since 2026-12-07
 */
@Component
public class PluginConfigAttributesCodec {

    /** JSON 处理器。 */
    private final ObjectMapper objectMapper;

    public PluginConfigAttributesCodec(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * 创建时的配置构建：只处理 schema 声明的字段。
     * 必填字段缺失、未知字段、类型错误或格式非法都会抛出字段级异常。
     */
    public ObjectNode buildForCreate(PluginConfigSchema schema, Map<String, Object> configValues) {
        rejectUnknownKeys(schema, configValues);
        ObjectNode attributes = objectMapper.createObjectNode();
        for (PluginConfigField field : schema.fields()) {
            boolean present = configValues.containsKey(field.key());
            Object value = configValues.get(field.key());
            if (field.secret()) {
                if (!present || value == null || isBlankString(value)) {
                    if (field.required()) {
                        throw fieldError(field.key(), "REQUIRED");
                    }
                    continue;
                }
                String secret = requireString(field, value);
                validateStringConstraints(field, secret);
                attributes.put(field.key(), secret);
                continue;
            }
            if (!present || value == null) {
                if (field.required()) {
                    throw fieldError(field.key(), "REQUIRED");
                }
                continue;
            }
            putValidatedValue(attributes, field, value);
        }
        return attributes;
    }

    /**
     * 修改时的配置合并：以已存储 attributes 为底稿，保留 schema 未声明的旧 key。
     * 密钥字段：缺失/空字符串 = 保留，非空字符串 = 替换，null = 清除（必填拒绝）。
     * 非密钥字段：按请求整体替换，缺失必填拒绝，缺失可选删除。
     */
    public ObjectNode mergeForUpdate(PluginConfigSchema schema,
                                     String existingAttributes,
                                     Map<String, Object> configValues) {
        rejectUnknownKeys(schema, configValues);
        ObjectNode attributes = parseAttributes(existingAttributes);
        for (PluginConfigField field : schema.fields()) {
            boolean present = configValues.containsKey(field.key());
            Object value = configValues.get(field.key());
            if (field.secret()) {
                if (!present || isBlankString(value)) {
                    if (field.required() && !isConfiguredSecret(attributes.get(field.key()))) {
                        throw fieldError(field.key(), "REQUIRED");
                    }
                    continue;
                }
                if (value == null) {
                    if (field.required()) {
                        throw fieldError(field.key(), "REQUIRED");
                    }
                    attributes.remove(field.key());
                    continue;
                }
                String secret = requireString(field, value);
                validateStringConstraints(field, secret);
                attributes.put(field.key(), secret);
                continue;
            }
            if (!present || value == null) {
                if (field.required()) {
                    throw fieldError(field.key(), "REQUIRED");
                }
                attributes.remove(field.key());
                continue;
            }
            putValidatedValue(attributes, field, value);
        }
        return attributes;
    }

    /** 按 schema 返回非密钥字段值；密钥字段不在此结果中。 */
    public Map<String, Object> visibleValues(PluginConfigSchema schema, String attributesJson) {
        ObjectNode attributes = parseAttributes(attributesJson);
        Map<String, Object> values = new LinkedHashMap<>();
        for (PluginConfigField field : schema.fields()) {
            JsonNode value = attributes.get(field.key());
            if (!field.secret() && value != null && !value.isNull()) {
                values.put(field.key(), value);
            }
        }
        return values;
    }

    /** 按 schema 返回密钥字段的已配置状态。 */
    public Map<String, Boolean> secretStates(PluginConfigSchema schema, String attributesJson) {
        ObjectNode attributes = parseAttributes(attributesJson);
        Map<String, Boolean> states = new LinkedHashMap<>();
        for (PluginConfigField field : schema.fields()) {
            if (field.secret()) {
                states.put(field.key(), isConfiguredSecret(attributes.get(field.key())));
            }
        }
        return states;
    }

    /**
     * 解析已存储的 attributes；非对象或非法 JSON 抛出通用解析异常。
     *
     * @throws IllegalArgumentException 非对象或非法 JSON 时抛出
     */
    public ObjectNode parseAttributes(String json) {
        if (json == null || json.isBlank()) {
            return objectMapper.createObjectNode();
        }
        try {
            JsonNode node = objectMapper.readTree(json);
            if (node instanceof ObjectNode objectNode) {
                return objectNode;
            }
            throw new IllegalArgumentException("attributes: EXPECTED_OBJECT");
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("attributes: INVALID_JSON");
        }
    }

    /**
     * 序列化插件私有配置；失败只返回通用内部错误，不输出配置内容。
     *
     * @throws IllegalStateException 序列化失败时抛出
     */
    public String serialize(ObjectNode attributes) {
        try {
            return objectMapper.writeValueAsString(attributes);
        } catch (Exception e) {
            throw new IllegalStateException("attributes: SERIALIZATION_FAILED");
        }
    }

    /** 按 schema 字段类型做通用校验并写入 ObjectNode。 */
    private void putValidatedValue(ObjectNode attributes, PluginConfigField field, Object value) {
        switch (field.type()) {
            case "text", "textarea", "url" -> {
                String text = requireString(field, value);
                validateStringConstraints(field, text);
                if ("url".equals(field.type())) {
                    validateUrl(field, text);
                }
                attributes.put(field.key(), text);
            }
            case "select" -> {
                String text = requireString(field, value);
                validateStringConstraints(field, text);
                if (field.options().stream().noneMatch(option -> option.value().equals(text))) {
                    throw fieldError(field.key(), "INVALID_OPTION");
                }
                attributes.put(field.key(), text);
            }
            case "number" -> {
                if (!(value instanceof Number number)) {
                    throw fieldError(field.key(), "EXPECTED_NUMBER");
                }
                double numberValue = number.doubleValue();
                if (field.min() != null && numberValue < field.min()) {
                    throw fieldError(field.key(), "LESS_THAN_MIN");
                }
                if (field.max() != null && numberValue > field.max()) {
                    throw fieldError(field.key(), "GREATER_THAN_MAX");
                }
                attributes.put(field.key(), numberValue);
            }
            case "boolean" -> {
                if (!(value instanceof Boolean bool)) {
                    throw fieldError(field.key(), "EXPECTED_BOOLEAN");
                }
                attributes.put(field.key(), bool);
            }
            case "multiselect" -> {
                List<String> values = requireStringList(field, value);
                Set<String> allowed = field.options().stream()
                        .map(PluginConfigOption::value)
                        .collect(Collectors.toSet());
                if (!allowed.containsAll(values)) {
                    throw fieldError(field.key(), "INVALID_OPTION");
                }
                attributes.set(field.key(), toArrayNode(values));
            }
            case "string-list" -> attributes.set(field.key(), toArrayNode(requireStringList(field, value)));
            default -> throw fieldError(field.key(), "UNSUPPORTED_TYPE");
        }
    }

    /** 通用字符串约束：长度和正则只在 schema 声明时生效。 */
    private void validateStringConstraints(PluginConfigField field, String value) {
        if (field.minLength() != null && value.length() < field.minLength()) {
            throw fieldError(field.key(), "TOO_SHORT");
        }
        if (field.maxLength() != null && value.length() > field.maxLength()) {
            throw fieldError(field.key(), "TOO_LONG");
        }
        if (field.pattern() != null && !Pattern.compile(field.pattern()).matcher(value).matches()) {
            throw fieldError(field.key(), "PATTERN_MISMATCH");
        }
    }

    /** url 类型只校验“绝对 URI”，不校验可达性；可达性属于插件认证阶段。 */
    private void validateUrl(PluginConfigField field, String value) {
        try {
            URI uri = URI.create(value);
            if (!uri.isAbsolute()) {
                throw fieldError(field.key(), "EXPECTED_ABSOLUTE_URL");
            }
        } catch (IllegalArgumentException e) {
            throw fieldError(field.key(), "EXPECTED_URL");
        }
    }

    /** 字符串字段要求非空白；密钥字段也走这里，但错误消息不会包含值。 */
    private String requireString(PluginConfigField field, Object value) {
        if (!(value instanceof String text) || text.isBlank()) {
            throw fieldError(field.key(), "EXPECTED_STRING");
        }
        return text;
    }

    /** 列表字段要求元素都是非空字符串；required 时不允许空数组。 */
    private List<String> requireStringList(PluginConfigField field, Object value) {
        if (!(value instanceof List<?> list) || (field.required() && list.isEmpty())) {
            throw fieldError(field.key(), "EXPECTED_STRING_LIST");
        }
        List<String> result = new ArrayList<>();
        for (Object item : list) {
            if (!(item instanceof String text) || text.isBlank()) {
                throw fieldError(field.key(), "EXPECTED_STRING_LIST");
            }
            result.add(text);
        }
        return result;
    }

    private ArrayNode toArrayNode(List<String> values) {
        ArrayNode arrayNode = objectMapper.createArrayNode();
        values.forEach(arrayNode::add);
        return arrayNode;
    }

    /** 请求里出现 schema 未声明的 key 时直接拒绝，避免拼写错误被静默写入。 */
    private void rejectUnknownKeys(PluginConfigSchema schema, Map<String, Object> configValues) {
        Set<String> keys = schema.fields().stream()
                .map(PluginConfigField::key)
                .collect(Collectors.toSet());
        for (String key : configValues.keySet()) {
            if (!keys.contains(key)) {
                throw fieldError(key, "UNKNOWN_FIELD");
            }
        }
    }

    /** 密钥是否已配置；空值和空白字符串都视为未配置。 */
    private boolean isConfiguredSecret(JsonNode value) {
        return value != null && !value.isNull() && !value.asString("").isBlank();
    }

    private boolean isBlankString(Object value) {
        return value instanceof String text && text.isBlank();
    }

    /** 字段级错误只携带字段 key 与错误类型，绝不回显提交值。 */
    private PluginConfigValidationException fieldError(String field, String error) {
        return new PluginConfigValidationException(field, error);
    }
}
