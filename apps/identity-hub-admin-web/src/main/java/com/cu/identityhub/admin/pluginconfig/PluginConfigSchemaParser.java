package com.cu.identityhub.admin.pluginconfig;

import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * 解析并校验插件 schema。只校验通用字段结构，不解释任何协议语义。
 *
 * @author kewen
 * @since 2026-12-07
 */
public final class PluginConfigSchemaParser {

    private static final int SUPPORTED_VERSION = 1;

    private static final Set<String> TOP_LEVEL_KEYS = Set.of(
            "schemaVersion", "pluginId", "title", "description", "fields");

    private static final Set<String> FIELD_KEYS = Set.of(
            "key", "label", "type", "required", "secret", "default", "placeholder", "help",
            "options", "min", "max", "minLength", "maxLength", "pattern", "itemPlaceholder",
            "visibleWhen");

    private static final Set<String> CONDITION_KEYS = Set.of("key", "equals");

    private static final Set<String> OPTION_KEYS = Set.of("value", "label");

    private static final Set<String> TYPES = Set.of(
            "text", "textarea", "url", "number", "boolean", "select", "multiselect", "string-list");

    private static final Set<String> STRING_TYPES = Set.of("text", "textarea", "url", "select");

    private static final Pattern FIELD_KEY_PATTERN = Pattern.compile("^[a-zA-Z][a-zA-Z0-9_]*$");

    private PluginConfigSchemaParser() {
    }

    /**
     * 解析并校验插件 schema。
     * 顺序：顶层结构 → schemaVersion/pluginId → fields 数组 → 每个字段的 key/type/约束。
     * 校验失败抛 IllegalArgumentException，由 catalog 标记为 INVALID，不阻断应用启动。
     */
    public static PluginConfigSchema parse(JsonNode root, String expectedPluginId) {
        if (root == null || !root.isObject()) {
            throw invalid("schema must be a JSON object");
        }
        rejectUnknown(root, TOP_LEVEL_KEYS, "schema");

        int schemaVersion = requiredInt(root, "schemaVersion");
        if (schemaVersion != SUPPORTED_VERSION) {
            throw invalid("unsupported schemaVersion: " + schemaVersion);
        }

        String pluginId = requiredText(root, "pluginId");
        if (!pluginId.equals(expectedPluginId)) {
            throw invalid("schema pluginId does not match plugin " + expectedPluginId);
        }

        String title = optionalText(root, "title");
        String description = optionalText(root, "description");

        JsonNode fieldsNode = root.get("fields");
        if (fieldsNode == null || !fieldsNode.isArray()) {
            throw invalid("fields must be an array");
        }

        // 字段 key 在同一个 schema 内必须唯一，避免前端 v-model 和存储 key 冲突。
        List<PluginConfigField> fields = new ArrayList<>();
        Set<String> keys = new HashSet<>();
        Map<String, PluginConfigField> earlierFields = new LinkedHashMap<>();
        for (JsonNode fieldNode : fieldsNode) {
            // earlierFields 只收已解析字段：visibleWhen 只能向后引用已声明的控制字段，
            // 前向引用会让编解码按声明顺序求值时读到尚未确定的值，并可能绕圈成环。
            PluginConfigField field = parseField(fieldNode, earlierFields);
            if (!keys.add(field.key())) {
                throw invalid("duplicate field key: " + field.key());
            }
            fields.add(field);
            earlierFields.put(field.key(), field);
        }
        return new PluginConfigSchema(schemaVersion, pluginId, title, description, fields);
    }

    private static PluginConfigField parseField(JsonNode node,
                                                Map<String, PluginConfigField> earlierFields) {
        if (node == null || !node.isObject()) {
            throw invalid("each field must be a JSON object");
        }
        rejectUnknown(node, FIELD_KEYS, "field");

        // 基础标识：key 只允许字母开头，便于作为 JSON key 与前端表单字段名。
        String key = requiredText(node, "key");
        if (!FIELD_KEY_PATTERN.matcher(key).matches()) {
            throw invalid("invalid field key: " + key);
        }
        String label = requiredText(node, "label");
        String type = requiredText(node, "type");
        if (!TYPES.contains(type)) {
            throw invalid("unsupported field type for " + key + ": " + type);
        }

        boolean required = optionalBoolean(node, "required");
        boolean secret = optionalBoolean(node, "secret");
        JsonNode defaultNode = node.get("default");
        // 先解析 options 再解析 default：select 默认值必须落在选项内，依赖顺序反过来无法校验。
        List<PluginConfigOption> options = parseOptions(node.get("options"), key, type);
        Object defaultValue = parseDefault(defaultNode, key, type, secret, options);

        // 其余是宿主可渲染/校验的通用约束；类型不匹配的约束在下面统一拒绝。
        String placeholder = optionalText(node, "placeholder");
        String help = optionalText(node, "help");
        Double min = optionalNumber(node, "min", key);
        Double max = optionalNumber(node, "max", key);
        Integer minLength = optionalInt(node, "minLength", key);
        Integer maxLength = optionalInt(node, "maxLength", key);
        String pattern = optionalText(node, "pattern");
        String itemPlaceholder = optionalText(node, "itemPlaceholder");

        if ((min != null || max != null) && !"number".equals(type)) {
            throw invalid("min/max are only valid for number field: " + key);
        }
        if (min != null && max != null && min > max) {
            throw invalid("min must not be greater than max for field: " + key);
        }
        if ((minLength != null || maxLength != null || pattern != null) && !STRING_TYPES.contains(type)) {
            throw invalid("minLength/maxLength/pattern are only valid for string field: " + key);
        }
        if (minLength != null && maxLength != null && minLength > maxLength) {
            throw invalid("minLength must not be greater than maxLength for field: " + key);
        }
        if (itemPlaceholder != null && !"string-list".equals(type)) {
            throw invalid("itemPlaceholder is only valid for string-list field: " + key);
        }
        if (pattern != null) {
            try {
                Pattern.compile(pattern);
            } catch (PatternSyntaxException e) {
                throw invalid("invalid pattern for field: " + key);
            }
        }

        PluginConfigCondition visibleWhen = parseVisibleWhen(
                node.get("visibleWhen"), key, earlierFields);

        return new PluginConfigField(key, label, type, required, secret, defaultValue,
                placeholder, help, options, min, max, minLength, maxLength, pattern, itemPlaceholder,
                visibleWhen);
    }

    /**
     * 解析字段显示条件。控制字段必须更早声明，且必须是可比较的标量字段。
     */
    private static PluginConfigCondition parseVisibleWhen(JsonNode node, String fieldKey,
                                                          Map<String, PluginConfigField> earlierFields) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (!node.isObject()) {
            throw invalid("visibleWhen must be an object for field: " + fieldKey);
        }
        rejectUnknown(node, CONDITION_KEYS, "visibleWhen");

        String controllerKey = requiredText(node, "key");
        PluginConfigField controller = earlierFields.get(controllerKey);
        if (controller == null) {
            throw invalid("visibleWhen.key must reference an earlier field for field: " + fieldKey);
        }
        // 控制字段不能是密钥：可见性需要读控制字段当前值，而密钥只写不回显（留空保留），
        // 拿它作条件会让表单被一个页面上不存在的值驱动，且比较结果本身会泄露密钥信息。
        if (controller.secret()) {
            throw invalid("visibleWhen.key must not be a secret field: " + controllerKey);
        }
        if ("multiselect".equals(controller.type()) || "string-list".equals(controller.type())) {
            throw invalid("visibleWhen.key must be a scalar field: " + controllerKey);
        }

        JsonNode equalsNode = node.get("equals");
        if (equalsNode == null || equalsNode.isNull()) {
            throw invalid("visibleWhen.equals is required for field: " + fieldKey);
        }
        Object expected = switch (controller.type()) {
            case "select" -> {
                if (!equalsNode.isString()) {
                    throw invalid("visibleWhen.equals must be a string for field: " + fieldKey);
                }
                String value = equalsNode.asString();
                if (controller.options().stream().noneMatch(option -> option.value().equals(value))) {
                    throw invalid("visibleWhen.equals must be one of the options for field: " + fieldKey);
                }
                yield value;
            }
            case "boolean" -> {
                if (!equalsNode.isBoolean()) {
                    throw invalid("visibleWhen.equals must be a boolean for field: " + fieldKey);
                }
                yield equalsNode.asBoolean();
            }
            case "number" -> {
                if (!equalsNode.isNumber()) {
                    throw invalid("visibleWhen.equals must be a number for field: " + fieldKey);
                }
                yield equalsNode.asDouble();
            }
            case "text", "textarea", "url" -> {
                if (!equalsNode.isString()) {
                    throw invalid("visibleWhen.equals must be a string for field: " + fieldKey);
                }
                yield equalsNode.asString();
            }
            default -> throw invalid("visibleWhen.key has unsupported type for field: " + fieldKey);
        };
        return new PluginConfigCondition(controllerKey, expected);
    }

    /**
     * 解析 select/multiselect 的 options。
     * 其他类型不允许声明 options；选项 value 在同一字段内必须唯一。
     */
    private static List<PluginConfigOption> parseOptions(JsonNode node, String fieldKey, String type) {
        boolean optionType = "select".equals(type) || "multiselect".equals(type);
        if (node == null || node.isNull()) {
            if (optionType) {
                throw invalid("options are required for field: " + fieldKey);
            }
            return List.of();
        }
        if (!optionType) {
            throw invalid("options are only valid for select/multiselect field: " + fieldKey);
        }
        if (!node.isArray() || node.isEmpty()) {
            throw invalid("options must be a non-empty array for field: " + fieldKey);
        }

        List<PluginConfigOption> options = new ArrayList<>();
        Set<String> values = new HashSet<>();
        for (JsonNode optionNode : node) {
            if (!optionNode.isObject()) {
                throw invalid("each option must be an object for field: " + fieldKey);
            }
            rejectUnknown(optionNode, OPTION_KEYS, "option");
            String value = requiredText(optionNode, "value");
            String label = requiredText(optionNode, "label");
            if (!values.add(value)) {
                throw invalid("duplicate option value for field: " + fieldKey);
            }
            options.add(new PluginConfigOption(value, label));
        }
        return options;
    }

    /**
     * 按字段类型校验默认值；密钥字段禁止声明默认值，避免把密钥写进 schema。
     */
    private static Object parseDefault(JsonNode node, String fieldKey, String type,
                                       boolean secret, List<PluginConfigOption> options) {
        if (node == null || node.isNull()) {
            return null;
        }
        // schema 随插件 JAR 分发并入库，密钥默认会把凭据写进制品与仓库，此为硬拒绝而非仅警告。
        if (secret) {
            throw invalid("secret field must not declare a default: " + fieldKey);
        }
        return switch (type) {
            case "text", "textarea", "url" -> {
                if (!node.isString()) {
                    throw invalid("default must be a string for field: " + fieldKey);
                }
                yield node.asString();
            }
            case "select" -> {
                if (!node.isString()) {
                    throw invalid("default must be a string for field: " + fieldKey);
                }
                String value = node.asString();
                if (options.stream().noneMatch(option -> option.value().equals(value))) {
                    throw invalid("default must be one of the options for field: " + fieldKey);
                }
                yield value;
            }
            case "number" -> {
                if (!node.isNumber()) {
                    throw invalid("default must be a number for field: " + fieldKey);
                }
                yield node.asDouble();
            }
            case "boolean" -> {
                if (!node.isBoolean()) {
                    throw invalid("default must be a boolean for field: " + fieldKey);
                }
                yield node.asBoolean();
            }
            case "multiselect", "string-list" -> {
                if (!node.isArray()) {
                    throw invalid("default must be an array for field: " + fieldKey);
                }
                List<String> values = new ArrayList<>();
                for (JsonNode item : node) {
                    if (!item.isString() || item.asString().isBlank()) {
                        throw invalid("default array items must be non-blank strings for field: " + fieldKey);
                    }
                    values.add(item.asString());
                }
                yield List.copyOf(values);
            }
            default -> throw invalid("unsupported field type for " + fieldKey + ": " + type);
        };
    }

    private static void rejectUnknown(JsonNode node, Set<String> allowed, String scope) {
        // 未知属性一律拒绝而非忽略：拼写错误的约束名（多一个字母）若被静默吞掉，
        // 字段会以比作者以为更宽松的约束运行，这种「假生效」比直接报错危险得多。
        for (String property : node.propertyNames()) {
            if (!allowed.contains(property)) {
                throw invalid("unknown " + scope + " property: " + property);
            }
        }
    }

    private static String requiredText(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isString() || value.asString().isBlank()) {
            throw invalid(field + " must be a non-blank string");
        }
        return value.asString();
    }

    private static String optionalText(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isString()) {
            throw invalid(field + " must be a string");
        }
        return value.asString().isBlank() ? null : value.asString();
    }

    private static int requiredInt(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isInt()) {
            throw invalid(field + " must be an integer");
        }
        return value.asInt();
    }

    private static boolean optionalBoolean(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return false;
        }
        if (!value.isBoolean()) {
            throw invalid(field + " must be a boolean");
        }
        return value.asBoolean();
    }

    private static Double optionalNumber(JsonNode node, String field, String fieldKey) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isNumber()) {
            throw invalid(field + " must be a number for field: " + fieldKey);
        }
        return value.asDouble();
    }

    private static Integer optionalInt(JsonNode node, String field, String fieldKey) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isInt() || value.asInt() < 0) {
            throw invalid(field + " must be a non-negative integer for field: " + fieldKey);
        }
        return value.asInt();
    }

    private static IllegalArgumentException invalid(String message) {
        return new IllegalArgumentException(message);
    }
}
