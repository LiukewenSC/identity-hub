package com.cu.identityhub.admin.pluginconfig;

import com.cu.identityhub.core.exception.ErrorDefinition;
import com.cu.identityhub.core.exception.BusinessException;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * 插件私有配置的通用编解码与校验：认证源、应用实例与通知源管理共用。
 *
 * <p>本类只认识 schema 声明的通用类型与约束，不解释 issuer、clientSecret、
 * redirectUris 等协议语义。字段错误只携带字段键与错误类型，由调用方传入目标错误定义。</p>
 *
 * @author kewen
 * @since 2026-12-07
 */
@Component
public class PluginConfigAttributesCodec {

    /** 配置编解码诊断日志；只记录异常类型，不记录配置值。 */
    private static final Logger log = LoggerFactory.getLogger(PluginConfigAttributesCodec.class);

    /** JSON 处理器。 */
    private final ObjectMapper objectMapper;

    public PluginConfigAttributesCodec(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * 创建时的配置构建：只处理 schema 声明的字段。
     * 必填字段缺失、未知字段、类型错误或格式非法都会抛出字段级业务异常。
     *
     * @param schema         配置 schema
     * @param configValues   提交的配置值
     * @param errorDefinition 目标错误定义
     * @return 构建后的 attributes
     */
    public ObjectNode buildForCreate(PluginConfigSchema schema, Map<String, Object> configValues,
                                     ErrorDefinition errorDefinition) {
        rejectUnknownKeys(schema, configValues, errorDefinition);
        ObjectNode attributes = objectMapper.createObjectNode();
        Map<String, Object> effectiveValues = initialEffectiveValues(schema, configValues, null);
        for (PluginConfigField field : schema.fields()) {
            if (!isVisible(field, effectiveValues)) {
                // 不可见字段既不校验也不落库，并从后续条件的可见值中移除。
                effectiveValues.remove(field.key());
                continue;
            }
            boolean present = configValues.containsKey(field.key());
            Object value = configValues.get(field.key());
            if (field.secret()) {
                // 创建无已存密钥可保留：缺失/null/空白三者都只剩「必填拒绝或不落库」，
                // 与更新时的三态语义不同，勿把这里的空白读取成「保留」。
                if (!present || value == null || isBlankString(value)) {
                    if (field.required()) {
                        throw fieldError(errorDefinition, field.key(), "REQUIRED");
                    }
                    syncEffectiveAfterWrite(field, attributes, effectiveValues);
                    continue;
                }
                String secret = requireString(field, value, errorDefinition);
                validateStringConstraints(field, secret, errorDefinition);
                attributes.put(field.key(), secret);
                syncEffectiveAfterWrite(field, attributes, effectiveValues);
                continue;
            }
            if (!present || value == null) {
                if (field.required()) {
                    throw fieldError(errorDefinition, field.key(), "REQUIRED");
                }
                syncEffectiveAfterWrite(field, attributes, effectiveValues);
                continue;
            }
            putValidatedValue(attributes, field, value, errorDefinition);
            syncEffectiveAfterWrite(field, attributes, effectiveValues);
        }
        return attributes;
    }

    /**
     * 修改时的配置合并：以已存储 attributes 为底稿，保留 schema 未声明的旧 key。
     * 密钥字段：缺失/空字符串 = 保留，非空字符串 = 替换，null = 清除（必填拒绝）。
     * 非密钥字段：按请求整体替换，缺失必填拒绝，缺失可选删除。
     *
     * @param schema            配置 schema
     * @param existingAttributes 已有 attributes JSON
     * @param configValues      提交的配置值
     * @param errorDefinition   目标错误定义
     * @return 合并后的 attributes
     */
    public ObjectNode mergeForUpdate(PluginConfigSchema schema,
                                     String existingAttributes,
                                     Map<String, Object> configValues,
                                     ErrorDefinition errorDefinition) {
        rejectUnknownKeys(schema, configValues, errorDefinition);
        ObjectNode attributes = parseAttributes(existingAttributes);
        Map<String, Object> effectiveValues = initialEffectiveValues(schema, configValues, attributes);
        // 声明顺序即求值顺序：每写完一个字段就 syncEffectiveAfterWrite 同步有效值，
        // 后续字段的 visibleWhen 读到的始终是「本轮已落定」的值而非提交原样。
        for (PluginConfigField field : schema.fields()) {
            if (!isVisible(field, effectiveValues)) {
                // 从可见变为不可见时，字段值和密钥都从存储中移除。
                attributes.remove(field.key());
                effectiveValues.remove(field.key());
                continue;
            }
            boolean present = configValues.containsKey(field.key());
            Object value = configValues.get(field.key());
            if (field.secret()) {
                // 三态第一态「保留」：缺失或空白字符串不动已存密钥（表单从不回显密钥，
                // 空白只能表示未改）。注意 null 不走此支——isBlankString(null)=false，
                // 它落到下方显式清除支，两支顺序不可调换。
                if (!present || isBlankString(value)) {
                    // 保留路径的必填校验核已存 attributes 而非有效值：有效值里可能混着 schema 默认值，
                    // 以它判定「已配置」会把从未真正存过密钥的必填字段放行。
                    if (field.required() && !isConfiguredSecret(attributes.get(field.key()))) {
                        throw fieldError(errorDefinition, field.key(), "REQUIRED");
                    }
                    syncEffectiveAfterWrite(field, attributes, effectiveValues);
                    continue;
                }
                // 三态第二态「清除」：只有显式 null 触发，删除已存密钥；必填字段拒绝清除以免实例静默失去凭据。
                if (value == null) {
                    if (field.required()) {
                        throw fieldError(errorDefinition, field.key(), "REQUIRED");
                    }
                    attributes.remove(field.key());
                    syncEffectiveAfterWrite(field, attributes, effectiveValues);
                    continue;
                }
                String secret = requireString(field, value, errorDefinition);
                validateStringConstraints(field, secret, errorDefinition);
                attributes.put(field.key(), secret);
                syncEffectiveAfterWrite(field, attributes, effectiveValues);
                continue;
            }
            if (!present || value == null) {
                if (field.required()) {
                    throw fieldError(errorDefinition, field.key(), "REQUIRED");
                }
                // 非密钥缺失即删除、与密钥的缺失保留不对称：非密钥表单整体回填，缺失只能表示管理员删了该值；
                // 若同样保留，删不掉的陈旧可选配置会一直生效。
                attributes.remove(field.key());
                syncEffectiveAfterWrite(field, attributes, effectiveValues);
                continue;
            }
            putValidatedValue(attributes, field, value, errorDefinition);
            syncEffectiveAfterWrite(field, attributes, effectiveValues);
        }
        return attributes;
    }

    /** 按 schema 返回可见的非密钥字段值；密钥字段与不可见字段不在此结果中。 */
    public Map<String, Object> visibleValues(PluginConfigSchema schema, String attributesJson) {
        ObjectNode attributes = parseAttributes(attributesJson);
        Map<String, Object> effectiveValues = initialEffectiveValues(schema, Map.of(), attributes);
        Map<String, Object> values = new LinkedHashMap<>();
        for (PluginConfigField field : schema.fields()) {
            if (!isVisible(field, effectiveValues)) {
                effectiveValues.remove(field.key());
                continue;
            }
            JsonNode value = attributes.get(field.key());
            // 展示结果里密钥字段整体缺席（详情另走 secretStates 只回是否已配置）：
            // 即使该密钥当前可见，也绝不把明文放进这个供页面回填的映射。
            if (!field.secret() && value != null && !value.isNull()) {
                values.put(field.key(), value);
            }
        }
        return values;
    }

    /** 返回可见密钥字段是否已配置的视图，不返回密钥内容。 */
    public Map<String, Boolean> secretStates(PluginConfigSchema schema, String attributesJson) {
        ObjectNode attributes = parseAttributes(attributesJson);
        Map<String, Object> effectiveValues = initialEffectiveValues(schema, Map.of(), attributes);
        Map<String, Boolean> states = new LinkedHashMap<>();
        for (PluginConfigField field : schema.fields()) {
            if (!isVisible(field, effectiveValues)) {
                effectiveValues.remove(field.key());
                continue;
            }
            if (field.secret()) {
                states.put(field.key(), isConfiguredSecret(attributes.get(field.key())));
            }
        }
        return states;
    }

    /**
     * 计算创建或更新前的有效字段值：已有 attributes 为底稿，提交值覆盖，缺失时使用 schema 默认值。
     * 密钥字段的“留空保留”语义在这里只用于可见性判断；密钥字段不能作为控制字段。
     */
    private Map<String, Object> initialEffectiveValues(PluginConfigSchema schema,
                                                       Map<String, Object> configValues,
                                                       ObjectNode existingAttributes) {
        Map<String, Object> effectiveValues = new LinkedHashMap<>();
        for (PluginConfigField field : schema.fields()) {
            JsonNode existing = existingAttributes == null ? null : existingAttributes.get(field.key());
            Object effective = toJavaValue(existing);
            if (effective == null && field.defaultValue() != null) {
                effective = field.defaultValue();
            }
            if (configValues.containsKey(field.key())) {
                Object submitted = configValues.get(field.key());
                if (field.secret()) {
                    // 有效值只服务于可见性判断：密钥留空（保留语义）不得冲掉底稿里的控制值，
                    // 否则以该字段为条件的 visibleWhen 会被误判，后续字段校验范围跟着错位。
                    if (submitted != null && !isBlankString(submitted)) {
                        effective = submitted;
                    }
                } else {
                    effective = submitted;
                }
            }
            if (effective != null) {
                effectiveValues.put(field.key(), effective);
            }
        }
        return effectiveValues;
    }

    /** 条件字段求值：只做通用标量比较，不解释字段语义。 */
    private boolean isVisible(PluginConfigField field, Map<String, Object> effectiveValues) {
        PluginConfigCondition condition = field.visibleWhen();
        if (condition == null) {
            return true;
        }
        return valuesEqual(effectiveValues.get(condition.key()), condition.equals());
    }

    private boolean valuesEqual(Object actual, Object expected) {
        // 数值统一按 double 比较：存量值经 toJavaValue 变 Double、条件期望值可能来自 JSON 的整型，
        // 直接 Objects.equals 会让 1 与 1.0 不等、同一条件在创建/更新两条路径判定漂移。
        if (actual instanceof Number actualNumber && expected instanceof Number expectedNumber) {
            return Double.compare(actualNumber.doubleValue(), expectedNumber.doubleValue()) == 0;
        }
        return Objects.equals(actual, expected);
    }

    /** 字段写入或移除后，同步有效值，供后续条件字段判断。 */
    private void syncEffectiveAfterWrite(PluginConfigField field, ObjectNode attributes,
                                         Map<String, Object> effectiveValues) {
        JsonNode value = attributes.get(field.key());
        if (value != null && !value.isNull()) {
            effectiveValues.put(field.key(), toJavaValue(value));
        } else if (field.defaultValue() != null) {
            effectiveValues.put(field.key(), field.defaultValue());
        } else {
            effectiveValues.remove(field.key());
        }
    }

    /** 把 JSON 标量或字符串数组转换为条件比较使用的 Java 值。 */
    private Object toJavaValue(JsonNode value) {
        if (value == null || value.isNull()) {
            return null;
        }
        if (value.isString()) {
            return value.asString();
        }
        if (value.isBoolean()) {
            return value.asBoolean();
        }
        if (value.isNumber()) {
            return value.asDouble();
        }
        if (value.isArray()) {
            List<String> values = new ArrayList<>();
            for (JsonNode item : value) {
                values.add(item.asString());
            }
            return List.copyOf(values);
        }
        return null;
    }

    /**
     * 反序列化已存储 attributes；失败按空对象处理，避免历史脏数据阻断管理面。
     */
    public ObjectNode parseAttributes(String attributesJson) {
        if (attributesJson == null || attributesJson.isBlank()) {
            return objectMapper.createObjectNode();
        }
        try {
            JsonNode node = objectMapper.readTree(attributesJson);
            return node instanceof ObjectNode objectNode ? objectNode : objectMapper.createObjectNode();
        } catch (Exception e) {
            log.warn("Failed to parse plugin attributes; treating as empty: exception={}",
                    e.getClass().getSimpleName());
            return objectMapper.createObjectNode();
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
            log.error("Failed to serialize plugin attributes: exception={}",
                    e.getClass().getSimpleName());
            throw new IllegalStateException("attributes: SERIALIZATION_FAILED");
        }
    }

    /** 按 schema 字段类型做通用校验并写入 ObjectNode。 */
    private void putValidatedValue(ObjectNode attributes, PluginConfigField field, Object value,
                                   ErrorDefinition errorDefinition) {
        switch (field.type()) {
            case "text", "textarea", "url" -> {
                String text = requireString(field, value, errorDefinition);
                validateStringConstraints(field, text, errorDefinition);
                if ("url".equals(field.type())) {
                    validateUrl(field, text, errorDefinition);
                }
                attributes.put(field.key(), text);
            }
            case "select" -> {
                String text = requireString(field, value, errorDefinition);
                validateStringConstraints(field, text, errorDefinition);
                if (field.options().stream().noneMatch(option -> option.value().equals(text))) {
                    throw fieldError(errorDefinition, field.key(), "INVALID_OPTION");
                }
                attributes.put(field.key(), text);
            }
            case "number" -> {
                if (!(value instanceof Number number)) {
                    throw fieldError(errorDefinition, field.key(), "EXPECTED_NUMBER");
                }
                double numberValue = number.doubleValue();
                if (field.min() != null && numberValue < field.min()) {
                    throw fieldError(errorDefinition, field.key(), "LESS_THAN_MIN");
                }
                if (field.max() != null && numberValue > field.max()) {
                    throw fieldError(errorDefinition, field.key(), "GREATER_THAN_MAX");
                }
                attributes.put(field.key(), numberValue);
            }
            case "boolean" -> {
                if (!(value instanceof Boolean bool)) {
                    throw fieldError(errorDefinition, field.key(), "EXPECTED_BOOLEAN");
                }
                attributes.put(field.key(), bool);
            }
            case "multiselect" -> {
                List<String> values = requireStringList(field, value, errorDefinition);
                Set<String> allowed = field.options().stream()
                        .map(PluginConfigOption::value)
                        .collect(Collectors.toSet());
                if (!allowed.containsAll(values)) {
                    throw fieldError(errorDefinition, field.key(), "INVALID_OPTION");
                }
                attributes.set(field.key(), toArrayNode(values));
            }
            case "string-list" -> attributes.set(field.key(),
                    toArrayNode(requireStringList(field, value, errorDefinition)));
            default -> throw fieldError(errorDefinition, field.key(), "UNSUPPORTED_TYPE");
        }
    }

    /** 通用字符串约束：长度和正则只在 schema 声明时生效。 */
    private void validateStringConstraints(PluginConfigField field, String value,
                                           ErrorDefinition errorDefinition) {
        if (field.minLength() != null && value.length() < field.minLength()) {
            throw fieldError(errorDefinition, field.key(), "TOO_SHORT");
        }
        if (field.maxLength() != null && value.length() > field.maxLength()) {
            throw fieldError(errorDefinition, field.key(), "TOO_LONG");
        }
        if (field.pattern() != null && !Pattern.compile(field.pattern()).matcher(value).matches()) {
            throw fieldError(errorDefinition, field.key(), "PATTERN_MISMATCH");
        }
    }

    /** url 类型只校验“绝对 URI”，不校验可达性；可达性属于插件认证阶段。 */
    private void validateUrl(PluginConfigField field, String value, ErrorDefinition errorDefinition) {
        try {
            URI uri = URI.create(value);
            if (!uri.isAbsolute()) {
                throw fieldError(errorDefinition, field.key(), "EXPECTED_ABSOLUTE_URL");
            }
        } catch (IllegalArgumentException e) {
            throw fieldError(errorDefinition, field.key(), "EXPECTED_URL");
        }
    }

    /** 字符串字段要求非空白；密钥字段也走这里，但错误消息不会包含值。 */
    private String requireString(PluginConfigField field, Object value, ErrorDefinition errorDefinition) {
        if (!(value instanceof String text) || text.isBlank()) {
            throw fieldError(errorDefinition, field.key(), "EXPECTED_STRING");
        }
        return text;
    }

    /** 列表字段要求元素都是非空字符串；required 时不允许空数组。 */
    private List<String> requireStringList(PluginConfigField field, Object value,
                                           ErrorDefinition errorDefinition) {
        if (!(value instanceof List<?> list) || (field.required() && list.isEmpty())) {
            throw fieldError(errorDefinition, field.key(), "EXPECTED_STRING_LIST");
        }
        List<String> result = new ArrayList<>();
        for (Object item : list) {
            if (!(item instanceof String text) || text.isBlank()) {
                throw fieldError(errorDefinition, field.key(), "EXPECTED_STRING_LIST");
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
    private void rejectUnknownKeys(PluginConfigSchema schema, Map<String, Object> configValues,
                                   ErrorDefinition errorDefinition) {
        Set<String> keys = schema.fields().stream()
                .map(PluginConfigField::key)
                .collect(Collectors.toSet());
        for (String key : configValues.keySet()) {
            if (!keys.contains(key)) {
                throw fieldError(errorDefinition, key, "UNKNOWN_FIELD");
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
    private BusinessException fieldError(ErrorDefinition errorDefinition, String field, String error) {
        return new BusinessException(errorDefinition, field + ": " + error);
    }
}
