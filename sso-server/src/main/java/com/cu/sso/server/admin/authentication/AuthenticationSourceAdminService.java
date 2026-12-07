package com.cu.sso.server.admin.authentication;

import com.cu.sso.plugin.core.AuthenticationPlugin;
import com.cu.sso.plugin.core.PluginRegistry;
import com.cu.sso.server.admin.authentication.dto.AuthenticationSourceDetail;
import com.cu.sso.server.admin.authentication.dto.AuthenticationSourceSummary;
import com.cu.sso.server.admin.authentication.dto.CreateAuthenticationSourceRequest;
import com.cu.sso.server.admin.authentication.dto.PluginCatalogItem;
import com.cu.sso.server.admin.authentication.dto.UpdateAuthenticationSourceRequest;
import com.cu.sso.server.admin.authentication.schema.PluginConfigField;
import com.cu.sso.server.admin.authentication.schema.PluginConfigOption;
import com.cu.sso.server.admin.authentication.schema.PluginConfigSchema;
import com.cu.sso.server.admin.authentication.schema.PluginConfigSchemaCatalog;
import com.cu.sso.server.admin.authentication.schema.PluginConfigSchemaDescriptor;
import com.cu.sso.server.exception.BusinessException;
import com.cu.sso.server.exception.ErrorCode;
import com.cu.sso.server.model.AuthenticationPluginInstance;
import com.cu.sso.server.repository.AuthenticationPluginInstanceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 认证源管理服务：插件目录、认证源 CRUD、启用/禁用，以及 schema 驱动的配置校验。
 * 宿主只做通用结构校验，不解释 OIDC/SAML 等协议语义。
 *
 * @author kewen
 * @since 2026-12-07
 */
@Service
public class AuthenticationSourceAdminService {

    /** 实例业务 ID 会进入公开回调路径，限制为 URL 安全的小写字符。 */
    private static final Pattern INSTANCE_ID_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9_-]{1,63}$");

    /** 宿主持有的本地账号映射白名单；id 作为 uuid 的兼容别名保留。 */
    private static final Set<String> USER_FIELD_MAPPINGS = Set.of("username", "uuid", "id", "email", "phone");

    private final AuthenticationPluginInstanceRepository instanceRepository;

    private final PluginRegistry pluginRegistry;

    private final PluginConfigSchemaCatalog schemaCatalog;

    private final ObjectMapper objectMapper;

    public AuthenticationSourceAdminService(AuthenticationPluginInstanceRepository instanceRepository,
                                            PluginRegistry pluginRegistry,
                                            PluginConfigSchemaCatalog schemaCatalog,
                                            ObjectMapper objectMapper) {
        this.instanceRepository = instanceRepository;
        this.pluginRegistry = pluginRegistry;
        this.schemaCatalog = schemaCatalog;
        this.objectMapper = objectMapper;
    }

    /**
     * 返回当前进程已加载的插件目录，并附带各自的 schema 加载状态。
     * 这里只做展示层排序；插件是否支持第一步认证由插件自身声明。
     */
    public List<PluginCatalogItem> listPlugins() {
        return pluginRegistry.getAllPlugins().stream()
                .sorted(Comparator.comparing(AuthenticationPlugin::displayName))
                .map(plugin -> {
                    PluginConfigSchemaDescriptor descriptor = schemaCatalog.find(plugin.authenticationPluginId());
                    return new PluginCatalogItem(
                            plugin.authenticationPluginId(),
                            plugin.displayName(),
                            plugin.authType().name(),
                            plugin.supportFirstAuth(),
                            descriptor.status().name(),
                            descriptor.schema(),
                            descriptor.error());
                })
                .toList();
    }

    /**
     * 管理列表包含已禁用实例；公开登录列表仍走仓储的 findAll()，两者不能混用。
     */
    public List<AuthenticationSourceSummary> listSources() {
        return instanceRepository.findAllIncludingDisabled().stream()
                .map(this::toSummary)
                .toList();
    }

    public AuthenticationSourceDetail getSource(String instanceId) {
        return toDetail(load(instanceId));
    }

    /**
     * 创建认证源实例。
     * 流程：校验宿主字段 → 确认插件已加载且 schema 可用 → 按 schema 校验插件配置
     * → 生成 UUID 落库 → 重新读取并返回字段级详情。
     *
     * @throws BusinessException 字段非法、实例已存在或插件配置校验失败时抛出
     */
    @Transactional
    public AuthenticationSourceDetail create(CreateAuthenticationSourceRequest request) {
        if (request == null) {
            throw new BusinessException(ErrorCode.MISSING_PARAMS, "request body: REQUIRED");
        }

        // 宿主字段：实例 ID、插件 ID、名称、安全等级、排序、启用状态、用户映射。
        String instanceId = requireInstanceId(request.authenticationPluginInstanceId());
        String pluginId = requirePluginId(request.authenticationPluginId());
        String name = requireName(request.name());
        int securityLevel = request.securityLevel() == null ? 5 : requireSecurityLevel(request.securityLevel());
        int displayOrder = request.displayOrder() == null ? 0 : request.displayOrder();
        boolean enabled = request.enabled() == null || request.enabled();
        String userFieldMapping = normalizeUserFieldMapping(request.userFieldMapping());

        if (instanceRepository.existsByInstanceId(instanceId)) {
            throw new BusinessException(ErrorCode.AUTHENTICATION_SOURCE_ALREADY_EXISTS,
                    "authenticationPluginInstanceId: ALREADY_EXISTS");
        }

        // 只允许创建带可用 schema 的插件实例；配置值完全由 schema 驱动，不做协议特判。
        PluginConfigSchema schema = requireSchema(pluginId);
        Map<String, Object> configValues = request.configValues() == null ? Map.of() : request.configValues();
        ObjectNode attributes = buildAttributesForCreate(schema, configValues);

        AuthenticationPluginInstance instance = new AuthenticationPluginInstance();
        instance.setAuthenticationPluginInstanceUuid(UUID.randomUUID().toString());
        instance.setAuthenticationPluginInstanceId(instanceId);
        instance.setAuthenticationPluginId(pluginId);
        instance.setName(name);
        instance.setSecurityLevel(securityLevel);
        instance.setEnabled(enabled);
        instance.setDisplayOrder(displayOrder);
        instance.setAuthPluginAttributes(serialize(attributes));
        instance.setUserFieldMapping(userFieldMapping);
        instanceRepository.insert(instance);

        // 插入后再读一次，保证响应的 enabled/排序等字段与数据库一致。
        return toDetail(load(instanceId));
    }

    /**
     * 修改认证源实例。
     * 实例 ID 与插件 ID 创建后不可变；启用状态走独立端点。
     * 插件配置在 schema 可用时做“保留未知 key + 密钥 keep/replace/clear”的合并。
     *
     * @throws BusinessException 实例不存在、身份字段被修改或配置校验失败时抛出
     */
    @Transactional
    public AuthenticationSourceDetail update(String instanceId, UpdateAuthenticationSourceRequest request) {
        if (request == null) {
            throw new BusinessException(ErrorCode.MISSING_PARAMS, "request body: REQUIRED");
        }
        AuthenticationPluginInstance instance = load(instanceId);

        // 身份字段不可变；请求里若带了不同值，直接拒绝而不是静默忽略。
        if (request.authenticationPluginInstanceId() != null
                && !request.authenticationPluginInstanceId().equals(instanceId)) {
            throw fieldError("authenticationPluginInstanceId", "IMMUTABLE");
        }
        if (request.authenticationPluginId() != null
                && !request.authenticationPluginId().equals(instance.getAuthenticationPluginId())) {
            throw fieldError("authenticationPluginId", "IMMUTABLE");
        }

        // 宿主字段按请求覆盖；未提供的字段保留原值。
        instance.setName(request.name() == null ? instance.getName() : requireName(request.name()));
        instance.setSecurityLevel(request.securityLevel() == null
                ? instance.getSecurityLevel() : requireSecurityLevel(request.securityLevel()));
        instance.setDisplayOrder(request.displayOrder() == null
                ? instance.getDisplayOrder() : request.displayOrder());
        instance.setUserFieldMapping(request.userFieldMapping() == null
                ? instance.getUserFieldMapping() : normalizeUserFieldMapping(request.userFieldMapping()));

        PluginConfigSchemaDescriptor descriptor = schemaCatalog.find(instance.getAuthenticationPluginId());
        Map<String, Object> configValues = request.configValues();
        if (descriptor.isAvailable()) {
            ObjectNode attributes = mergeAttributesForUpdate(
                    descriptor.schema(),
                    instance.getAuthPluginAttributes(),
                    configValues == null ? Map.of() : configValues);
            instance.setAuthPluginAttributes(serialize(attributes));
        } else if (configValues != null && !configValues.isEmpty()) {
            // schema 不可用时禁止改插件配置，但允许继续修改名称、排序等宿主字段。
            throw fieldError("configValues", "SCHEMA_UNAVAILABLE");
        }

        instanceRepository.update(instance);
        return toDetail(load(instanceId));
    }

    /**
     * 只切换启用状态，避免把配置修改和启停混在同一次更新里。
     *
     * @throws BusinessException enabled 缺失或实例不存在时抛出
     */
    @Transactional
    public AuthenticationSourceSummary setEnabled(String instanceId, Boolean enabled) {
        if (enabled == null) {
            throw new BusinessException(ErrorCode.MISSING_PARAMS, "enabled: REQUIRED");
        }
        AuthenticationPluginInstance instance = load(instanceId);
        instanceRepository.updateEnabled(instance.getAuthenticationPluginInstanceId(), enabled);
        instance.setEnabled(enabled);
        return toSummary(instance);
    }

    /**
     * 永久删除实例；种子脚本由 seed_state 保护，不会在重启时复活已删除的种子实例。
     */
    @Transactional
    public void delete(String instanceId) {
        AuthenticationPluginInstance instance = load(instanceId);
        instanceRepository.deleteByInstanceId(instance.getAuthenticationPluginInstanceId());
    }

    /** 懒加载实例；不存在统一映射为 AUTHENTICATION_PLUGIN_INSTANCE_NOT_FOUND。 */
    private AuthenticationPluginInstance load(String instanceId) {
        return instanceRepository.findByAuthenticationPluginInstanceId(instanceId)
                .orElseThrow(() -> new BusinessException(ErrorCode.AUTHENTICATION_PLUGIN_INSTANCE_NOT_FOUND));
    }

    /** 列表摘要不包含任何配置值，只暴露宿主字段和插件展示信息。 */
    private AuthenticationSourceSummary toSummary(AuthenticationPluginInstance instance) {
        AuthenticationPlugin plugin = pluginRegistry
                .findByAuthenticationPluginId(instance.getAuthenticationPluginId())
                .orElse(null);
        return new AuthenticationSourceSummary(
                instance.getAuthenticationPluginInstanceId(),
                instance.getAuthenticationPluginId(),
                instance.getName(),
                plugin == null ? null : plugin.displayName(),
                plugin == null ? null : plugin.authType().name(),
                plugin != null,
                instance.isEnabled(),
                instance.getSecurityLevel(),
                instance.getDisplayOrder(),
                instance.getUserFieldMapping());
    }

    private AuthenticationSourceDetail toDetail(AuthenticationPluginInstance instance) {
        AuthenticationPlugin plugin = pluginRegistry
                .findByAuthenticationPluginId(instance.getAuthenticationPluginId())
                .orElse(null);
        PluginConfigSchemaDescriptor descriptor = schemaCatalog.find(instance.getAuthenticationPluginId());
        Map<String, Object> configValues = new LinkedHashMap<>();
        Map<String, Boolean> secretStates = new LinkedHashMap<>();

        // 只暴露 schema 声明的字段：非密钥返回值，密钥只返回 configured 状态。
        // 未声明的历史 key 继续留在存储里，但不出现在详情响应中。
        if (descriptor.isAvailable()) {
            ObjectNode attributes = parseAttributes(instance.getAuthPluginAttributes());
            for (PluginConfigField field : descriptor.schema().fields()) {
                JsonNode value = attributes.get(field.key());
                if (field.secret()) {
                    secretStates.put(field.key(), isConfiguredSecret(value));
                } else if (value != null && !value.isNull()) {
                    configValues.put(field.key(), value);
                }
            }
        }

        return new AuthenticationSourceDetail(
                instance.getAuthenticationPluginInstanceId(),
                instance.getAuthenticationPluginId(),
                instance.getName(),
                plugin == null ? null : plugin.displayName(),
                plugin == null ? null : plugin.authType().name(),
                plugin != null,
                instance.isEnabled(),
                instance.getSecurityLevel(),
                instance.getDisplayOrder(),
                instance.getUserFieldMapping(),
                configValues,
                secretStates);
    }

    /**
     * 创建时的配置构建：只处理 schema 声明的字段。
     * - 必填字段缺失直接拒绝；
     * - 密钥字段要求非空，且只写不返回；
     * - 未知请求 key 在进入循环前统一拒绝。
     */
    private ObjectNode buildAttributesForCreate(PluginConfigSchema schema, Map<String, Object> configValues) {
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
    private ObjectNode mergeAttributesForUpdate(PluginConfigSchema schema,
                                                String existingAttributes,
                                                Map<String, Object> configValues) {
        rejectUnknownKeys(schema, configValues);
        ObjectNode attributes = parseAttributes(existingAttributes);
        for (PluginConfigField field : schema.fields()) {
            boolean present = configValues.containsKey(field.key());
            Object value = configValues.get(field.key());
            if (field.secret()) {
                // 前端未修改密码框时通常提交空字符串；这里按“保留原值”处理。
                if (!present || isBlankString(value)) {
                    if (field.required() && !isConfiguredSecret(attributes.get(field.key()))) {
                        throw fieldError(field.key(), "REQUIRED");
                    }
                    continue;
                }
                // 显式 null 表示清除；必填密钥不允许清除。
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

    /**
     * 按 schema 字段类型做通用校验并写入 ObjectNode。
     * 这里只认识 text/url/number/... 等通用类型，不认识 issuer、scopes 等协议语义。
     */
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
                        .collect(java.util.stream.Collectors.toSet());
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
                .collect(java.util.stream.Collectors.toSet());
        for (String key : configValues.keySet()) {
            if (!keys.contains(key)) {
                throw fieldError(key, "UNKNOWN_FIELD");
            }
        }
    }

    /** 创建和改配置都要求插件 schema 可用；schema 缺失/非法时管理面只允许宿主字段操作。 */
    private PluginConfigSchema requireSchema(String pluginId) {
        PluginConfigSchemaDescriptor descriptor = schemaCatalog.find(pluginId);
        if (!descriptor.isAvailable()) {
            throw fieldError("configValues", "SCHEMA_UNAVAILABLE");
        }
        return descriptor.schema();
    }

    /** 实例业务 ID 会进入公开回调路径，必须是 URL 安全且稳定的。 */
    private String requireInstanceId(String instanceId) {
        if (instanceId == null || !INSTANCE_ID_PATTERN.matcher(instanceId).matches()) {
            throw new BusinessException(ErrorCode.INVALID_AUTHENTICATION_SOURCE_ID,
                    "authenticationPluginInstanceId: INVALID");
        }
        return instanceId;
    }

    /** 插件必须当前已加载；未加载的插件不能新建实例。 */
    private String requirePluginId(String pluginId) {
        if (pluginId == null || pluginId.isBlank()) {
            throw new BusinessException(ErrorCode.MISSING_PARAMS, "authenticationPluginId: REQUIRED");
        }
        if (pluginRegistry.findByAuthenticationPluginId(pluginId).isEmpty()) {
            throw new BusinessException(ErrorCode.PLUGIN_NOT_FOUND, "authenticationPluginId: PLUGIN_NOT_LOADED");
        }
        return pluginId;
    }

    /** 名称必填；这里只做空白校验，长度和展示规则由前端/产品决定。 */
    private String requireName(String name) {
        if (name == null || name.isBlank()) {
            throw fieldError("name", "REQUIRED");
        }
        return name;
    }

    /** 安全等级当前只要求非负，具体业务语义后续再收敛。 */
    private int requireSecurityLevel(int securityLevel) {
        if (securityLevel < 0) {
            throw fieldError("securityLevel", "MUST_BE_NON_NEGATIVE");
        }
        return securityLevel;
    }

    /** 用户映射字段必须落在宿主的本地账号查询白名单内。 */
    private String normalizeUserFieldMapping(String mapping) {
        String normalized = mapping == null || mapping.isBlank() ? "username" : mapping;
        if (!USER_FIELD_MAPPINGS.contains(normalized)) {
            throw fieldError("userFieldMapping", "UNSUPPORTED");
        }
        return normalized;
    }

    /**
     * 解析已存储的 attributes 为 ObjectNode。
     * 这里只在宿主侧做合并/展示裁剪，解析结果不会作为原始 attributes 返回给前端。
     */
    private ObjectNode parseAttributes(String json) {
        if (json == null || json.isBlank()) {
            return objectMapper.createObjectNode();
        }
        try {
            JsonNode node = objectMapper.readTree(json);
            if (node instanceof ObjectNode objectNode) {
                return objectNode;
            }
            throw new BusinessException(ErrorCode.INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG,
                    "attributes: EXPECTED_OBJECT");
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            // 异常消息不包含原始 JSON，避免密钥等敏感内容进入响应或日志。
            throw new BusinessException(ErrorCode.INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG,
                    "attributes: INVALID_JSON");
        }
    }

    /** 序列化插件私有配置；失败只返回通用内部错误，不输出配置内容。 */
    private String serialize(ObjectNode attributes) {
        try {
            return objectMapper.writeValueAsString(attributes);
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "attributes: SERIALIZATION_FAILED");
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
    private BusinessException fieldError(String field, String error) {
        return new BusinessException(ErrorCode.INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG,
                field + ": " + error);
    }
}
